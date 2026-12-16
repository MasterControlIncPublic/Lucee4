package lucee.runtime.reflection.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.lang.reflect.Method;

import lucee.runtime.type.Collection.Key;
import lucee.runtime.type.KeyImpl;

import org.junit.jupiter.api.Test;

public class SoftMethodStorageTest {

	public static class Sample {
		public void run() {}

		public void run(int a) {}

		public void run(String a) {}
	}

	@Test
	public void returnsTheMethodsForAnArgumentCount() {
		SoftMethodStorage storage = new SoftMethodStorage();
		Key run = KeyImpl.init("run");
		Method[] none = storage.getMethods(Sample.class, run, 0);
		Method[] one = storage.getMethods(Sample.class, run, 1);
		assertEquals(1, none.length);
		assertEquals(0, none[0].getParameterCount());
		assertEquals(2, one.length);
		for (Method m: one) assertEquals(1, m.getParameterCount());
		assertNull(storage.getMethods(Sample.class, run, 2));
		assertNull(storage.getMethods(Sample.class, run, -1));
		assertNull(storage.getMethods(Sample.class, KeyImpl.init("missing"), 0));
	}
}
