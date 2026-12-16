package lucee.runtime.reflection.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.Collections;

import lucee.runtime.type.Collection.Key;
import lucee.runtime.type.KeyImpl;

import org.junit.jupiter.api.Test;

public class ReflectionStorageTest {

	private static final Key[] NAMES = { KeyImpl.init("toString"), KeyImpl.init("get"), KeyImpl.init("size"), KeyImpl.init("add"), KeyImpl.init("equals"),
			KeyImpl.init("hashCode") };

	public static class Sample {
		public int value;

		public Sample() {}

		public Sample(int a) {}

		public void run() {}

		public void run(int a) {}
	}

	private static class IsolatedLoader extends ClassLoader {
		private final byte[] bytes;

		IsolatedLoader(byte[] bytes) {
			super(ReflectionStorageTest.class.getClassLoader());
			this.bytes = bytes;
		}

		@Override
		protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
			if (!name.equals(Sample.class.getName())) return super.loadClass(name, resolve);
			synchronized (getClassLoadingLock(name)) {
				Class<?> c = findLoadedClass(name);
				return c != null ? c : defineClass(name, bytes, 0, bytes.length);
			}
		}
	}

	@Test
	public void constructorStorageReturnsTheConstructorsForAnArgumentCount() {
		WeakConstructorStorage storage = new WeakConstructorStorage();
		assertEquals(0, storage.getConstructors(Sample.class, 0)[0].getParameterCount());
		assertEquals(1, storage.getConstructors(Sample.class, 1)[0].getParameterCount());
		assertNull(storage.getConstructors(Sample.class, 2));
	}

	@Test
	public void fieldStorageReturnsTheFieldsForAName() {
		WeakFieldStorage storage = new WeakFieldStorage();
		assertEquals("value", storage.getFields(Sample.class, "value")[0].getName());
		assertNull(storage.getFields(Sample.class, "missing"));
	}

	@Test
	public void firstLookupsFromManyThreadsAllSeeTheSamePublishedTable() throws Exception {
		List<Class<?>> classes = SoftMethodStorageRace.candidateClasses(300);
		int threads = 32;
		for (int round = 0; round < 20; round++) {
			SoftMethodStorage storage = new SoftMethodStorage();
			List<Map<String, Method[]>> seenByThread = runThreads(threads, seen -> {
				for (Class<?> c: classes) {
					for (Key name: NAMES) {
						for (int count = 0; count < 3; count++) {
							Method[] methods = storage.getMethods(c, name, count);
							if (methods != null) seen.put(c.getName() + "#" + name.getString() + "#" + count, methods);
						}
					}
				}
			});
			assertAllSame(seenByThread);
		}
	}

	@Test
	public void firstConstructorLookupsFromManyThreadsAllSeeTheSamePublishedTable() throws Exception {
		List<Class<?>> classes = SoftMethodStorageRace.candidateClasses(300);
		for (int round = 0; round < 20; round++) {
			WeakConstructorStorage storage = new WeakConstructorStorage();
			List<Map<String, Constructor[]>> seenByThread = runThreads(32, seen -> {
				for (Class<?> c: classes) {
					for (int count = 0; count < 3; count++) {
						Constructor[] found = storage.getConstructors(c, count);
						if (found != null) seen.put(c.getName() + "#" + count, found);
					}
				}
			});
			assertAllSame(seenByThread);
		}
	}

	@Test
	public void firstFieldLookupsFromManyThreadsAllSeeTheSamePublishedTable() throws Exception {
		List<Class<?>> classes = SoftMethodStorageRace.candidateClasses(300);
		for (int round = 0; round < 20; round++) {
			WeakFieldStorage storage = new WeakFieldStorage();
			List<Map<String, Field[]>> seenByThread = runThreads(32, seen -> {
				for (Class<?> c: classes) {
					for (Field f: c.getFields()) {
						Field[] found = storage.getFields(c, f.getName());
						if (found != null) seen.put(c.getName() + "#" + f.getName(), found);
					}
				}
			});
			assertAllSame(seenByThread);
		}
	}

	@Test
	public void methodStorageDoesNotKeepAClassLoaderAlive() throws Exception {
		SoftMethodStorage storage = new SoftMethodStorage();
		assertAllReleased(fill(40, clazz -> storage.getMethods(clazz, KeyImpl.init("run"), 0)));
	}

	@Test
	public void constructorStorageDoesNotKeepAClassLoaderAlive() throws Exception {
		WeakConstructorStorage storage = new WeakConstructorStorage();
		assertAllReleased(fill(40, clazz -> storage.getConstructors(clazz, 0)));
	}

	@Test
	public void fieldStorageDoesNotKeepAClassLoaderAlive() throws Exception {
		WeakFieldStorage storage = new WeakFieldStorage();
		assertAllReleased(fill(40, clazz -> storage.getFields(clazz, "value")));
	}

	private static <T> List<Map<String, T>> runThreads(int threads, Consumer<Map<String, T>> body) throws Exception {
		List<Map<String, T>> seenByThread = new ArrayList<>();
		CountDownLatch start = new CountDownLatch(1);
		CountDownLatch done = new CountDownLatch(threads);
		List<Throwable> errors = Collections.synchronizedList(new ArrayList<>());
		for (int t = 0; t < threads; t++) {
			Map<String, T> seen = new HashMap<>();
			seenByThread.add(seen);
			Thread thread = new Thread(() -> {
				try {
					start.await();
					body.accept(seen);
				}
				catch (Throwable e) {
					errors.add(e);
				}
				finally {
					done.countDown();
				}
			});
			thread.setDaemon(true);
			thread.start();
		}
		start.countDown();
		assertTrue(done.await(60, TimeUnit.SECONDS), "lookups did not finish");
		assertTrue(errors.isEmpty(), "lookup threw: " + errors);
		return seenByThread;
	}

	private static <T> void assertAllSame(List<Map<String, T>> seenByThread) {
		Map<String, Set<T>> distinct = new HashMap<>();
		for (Map<String, T> seen: seenByThread) {
			for (Map.Entry<String, T> e: seen.entrySet()) {
				distinct.computeIfAbsent(e.getKey(), k -> Collections.newSetFromMap(new IdentityHashMap<>())).add(e.getValue());
			}
		}
		assertTrue(!distinct.isEmpty(), "nothing was looked up");
		for (Map.Entry<String, Set<T>> e: distinct.entrySet()) {
			assertEquals(1, e.getValue().size(), e.getKey() + " was served from " + e.getValue().size() + " different tables");
		}
	}

	private static List<WeakReference<ClassLoader>> fill(int count, Consumer<Class<?>> lookup) throws Exception {
		byte[] bytes;
		try (InputStream in = ReflectionStorageTest.class.getResourceAsStream("ReflectionStorageTest$Sample.class")) {
			bytes = in.readAllBytes();
		}
		List<WeakReference<ClassLoader>> loaders = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			ClassLoader loader = new IsolatedLoader(bytes);
			Class<?> clazz = loader.loadClass(Sample.class.getName());
			assertNotNull(clazz);
			lookup.accept(clazz);
			loaders.add(new WeakReference<>(loader));
		}
		return loaders;
	}

	/** Values are held softly, so the loaders only go once the heap is under pressure. */
	private static void assertAllReleased(List<WeakReference<ClassLoader>> loaders) throws Exception {
		List<byte[]> hog = new ArrayList<>();
		long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(120);
		try {
			while (alive(loaders) > 0 && System.nanoTime() < deadline) {
				System.gc();
				hog.add(new byte[32 << 20]);
			}
		}
		catch (OutOfMemoryError e) {
			// soft references are cleared before this is thrown
		}
		hog = null;
		for (int i = 0; i < 20 && alive(loaders) > 0; i++) {
			System.gc();
			Thread.sleep(50);
		}
		assertEquals(0, alive(loaders), "class loaders are still reachable through the storage");
	}

	private static long alive(List<WeakReference<ClassLoader>> loaders) {
		return loaders.stream().filter(r -> r.get() != null).count();
	}
}
