package lucee.runtime.reflection.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

public class ClassCacheTest {

	public static class Sample {
		public void run() {}
	}

	/** Defines its own copy of Sample so the class can be unloaded with the loader. */
	private static class IsolatedLoader extends ClassLoader {
		private final byte[] bytes;

		IsolatedLoader(byte[] bytes) {
			super(ClassCacheTest.class.getClassLoader());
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

	static byte[] sampleBytes() throws Exception {
		try (InputStream in = ClassCacheTest.class.getResourceAsStream("ClassCacheTest$Sample.class")) {
			return in.readAllBytes();
		}
	}

	@Test
	public void returnsTheCachedValueOnLaterLookups() {
		ClassCache<Object> cache = new ClassCache<>();
		AtomicInteger builds = new AtomicInteger();
		Object first = cache.get(String.class, c -> {
			builds.incrementAndGet();
			return new Object();
		});
		Object second = cache.get(String.class, c -> {
			builds.incrementAndGet();
			return new Object();
		});
		assertSame(first, second);
		assertEquals(1, builds.get());
	}

	@Test
	public void concurrentMissesAllReceiveTheSamePublishedValue() throws Exception {
		int threads = 32;
		for (int round = 0; round < 50; round++) {
			ClassCache<Object> cache = new ClassCache<>();
			CountDownLatch start = new CountDownLatch(1);
			ExecutorService pool = Executors.newFixedThreadPool(threads);
			try {
				List<Future<Object>> results = new ArrayList<>();
				for (int t = 0; t < threads; t++) {
					results.add(pool.submit(() -> {
						start.await();
						return cache.get(String.class, c -> new Object());
					}));
				}
				start.countDown();
				Object expected = results.get(0).get(20, TimeUnit.SECONDS);
				for (Future<Object> f: results) assertSame(expected, f.get(20, TimeUnit.SECONDS));
			}
			finally {
				pool.shutdownNow();
			}
		}
	}

	@Test
	public void slowBuildForOneClassDoesNotBlockOtherClasses() throws Exception {
		ClassCache<Object> cache = new ClassCache<>();
		CountDownLatch building = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		ExecutorService pool = Executors.newFixedThreadPool(2);
		try {
			Future<Object> slow = pool.submit(() -> cache.get(String.class, c -> {
				building.countDown();
				try {
					release.await();
				}
				catch (InterruptedException e) {
					Thread.currentThread().interrupt();
				}
				return new Object();
			}));
			assertTrue(building.await(10, TimeUnit.SECONDS));

			Future<Object> other = pool.submit(() -> cache.get(Integer.class, c -> new Object()));
			assertNotNull(other.get(10, TimeUnit.SECONDS));

			release.countDown();
			assertNotNull(slow.get(10, TimeUnit.SECONDS));
		}
		finally {
			release.countDown();
			pool.shutdownNow();
		}
	}

	@Test
	public void doesNotKeepAClassLoaderAlive() throws Exception {
		byte[] bytes = sampleBytes();
		ClassCache<Object> cache = new ClassCache<>();
		WeakReference<ClassLoader> loader = fill(cache, bytes);

		for (int i = 0; i < 50 && loader.get() != null; i++) {
			System.gc();
			Thread.sleep(50);
		}
		assertNull(loader.get(), "class loader is still reachable through the cache");

		cache.get(String.class, c -> new Object());
		assertEquals(1, cache.size(), "entry of the unloaded class was not purged");
	}

	private static WeakReference<ClassLoader> fill(ClassCache<Object> cache, byte[] bytes) throws Exception {
		ClassLoader loader = new IsolatedLoader(bytes);
		Class<?> clazz = loader.loadClass(Sample.class.getName());
		cache.get(clazz, c -> new Object());
		return new WeakReference<>(loader);
	}
}
