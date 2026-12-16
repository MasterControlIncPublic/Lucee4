package lucee.runtime.reflection.storage;

import java.lang.ref.ReferenceQueue;
import java.lang.ref.SoftReference;
import java.lang.ref.WeakReference;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * Lock-free cache of per-class data. Keys are held weakly and values softly, so a cached entry never
 * keeps a class or its class loader alive on its own. Concurrent misses for the same class all end up
 * with the same published value.
 */
final class ClassCache<V> {

	private final ConcurrentHashMap<Object, SoftReference<V>> map = new ConcurrentHashMap<Object, SoftReference<V>>();
	private final ReferenceQueue<Class<?>> queue = new ReferenceQueue<Class<?>>();

	V get(Class<?> clazz, Function<Class<?>, V> builder) {
		Lookup lookup = new Lookup(clazz);
		SoftReference<V> ref = map.get(lookup);
		V value = ref == null ? null : ref.get();
		if (value != null) return value;

		V built = builder.apply(clazz);
		SoftReference<V> fresh = new SoftReference<V>(built);
		purge();
		while (true) {
			if (ref == null) {
				ref = map.putIfAbsent(new Ref(clazz, queue), fresh);
				if (ref == null) return built;
			}
			else if (map.replace(lookup, ref, fresh)) return built;
			else ref = map.get(lookup);

			value = ref == null ? null : ref.get();
			if (value != null) return value;
		}
	}

	int size() {
		purge();
		return map.size();
	}

	private void purge() {
		Object stale;
		while ((stale = queue.poll()) != null) {
			map.remove(stale);
		}
	}

	private static final class Lookup {
		private final Class<?> clazz;

		Lookup(Class<?> clazz) {
			this.clazz = clazz;
		}

		@Override
		public int hashCode() {
			return System.identityHashCode(clazz);
		}

		@Override
		public boolean equals(Object other) {
			if (other instanceof Lookup) return ((Lookup) other).clazz == clazz;
			if (other instanceof Ref) return ((Ref) other).get() == clazz;
			return false;
		}
	}

	private static final class Ref extends WeakReference<Class<?>> {
		private final int hash;

		Ref(Class<?> clazz, ReferenceQueue<Class<?>> queue) {
			super(clazz, queue);
			hash = System.identityHashCode(clazz);
		}

		@Override
		public int hashCode() {
			return hash;
		}

		@Override
		public boolean equals(Object other) {
			if (other == this) return true;
			if (other instanceof Lookup) return get() == ((Lookup) other).clazz;
			if (other instanceof Ref) {
				Class<?> mine = get();
				return mine != null && mine == ((Ref) other).get();
			}
			return false;
		}
	}
}
