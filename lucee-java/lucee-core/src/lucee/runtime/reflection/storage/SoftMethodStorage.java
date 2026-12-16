/**
 *
 * Copyright (c) 2014, the Railo Company Ltd. All rights reserved.
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either 
 * version 2.1 of the License, or (at your option) any later version.
 * 
 * This library is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
 * Lesser General Public License for more details.
 * 
 * You should have received a copy of the GNU Lesser General Public 
 * License along with this library.  If not, see <http://www.gnu.org/licenses/>.
 * 
 **/
package lucee.runtime.reflection.storage;

import java.lang.ref.SoftReference;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import lucee.runtime.type.Collection;
import lucee.runtime.type.Collection.Key;
import lucee.runtime.type.KeyImpl;

/**
 * Method Storage Class
 */
public final class SoftMethodStorage {
	private final Map<Class,SoftReference<Map<Key,Method[][]>>> map=new ConcurrentHashMap<Class, SoftReference<Map<Key,Method[][]>>>();
	
	/**
	 * returns a methods matching given criteria or null if method doesn't exist
	 * @param clazz clazz to get methods from
	 * @param methodName Name of the Method to get
	 * @param count wished count of arguments
	 * @return matching Methods as Array
	 */
	public Method[] getMethods(Class clazz,Collection.Key methodName, int count) {
		SoftReference<Map<Key,Method[][]>> ref=map.get(clazz);
		Map<Key,Method[][]> methodsMap = ref==null?null:ref.get();
		if(methodsMap==null) 
			methodsMap=store(clazz);
		
		Method[][] methods = methodsMap.get(methodName);
		if(methods==null || count<0 || count>=methods.length) return null;
		return methods[count];
	}


	/**
	 * store a class with his methods, indexed by method name and then by argument count
	 * @param clazz
	 * @return returns stored struct
	 */
	private Map<Key,Method[][]> store(Class clazz) {
		Map<Key,Method[][]> methodsMap=new HashMap<Key,Method[][]>();
		for(Method method:clazz.getMethods()) {
			Key name=KeyImpl.init(method.getName());
			int count=method.getParameterTypes().length;
			Method[][] byCount=methodsMap.get(name);
			if(byCount==null) byCount=new Method[count+1][];
			else if(byCount.length<=count) byCount=Arrays.copyOf(byCount,count+1);
			
			Method[] same=byCount[count];
			same=same==null?new Method[1]:Arrays.copyOf(same,same.length+1);
			same[same.length-1]=method;
			byCount[count]=same;
			methodsMap.put(name,byCount);
		}
		map.put(clazz,new SoftReference<Map<Key,Method[][]>>(methodsMap));
		return methodsMap;
	}
}
