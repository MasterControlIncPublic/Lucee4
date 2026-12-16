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

import java.lang.reflect.Constructor;
import java.util.Arrays;

/**
 * Constructor Storage Class
 */
public final class WeakConstructorStorage {
	private final ClassCache<Constructor[][]> cache=new ClassCache<Constructor[][]>();
	
	/**
	 * returns a constructor matching given criteria or null if Constructor doesn't exist
	 * @param clazz Class to get Constructor for
	 * @param count count of arguments for the constructor
	 * @return returns the constructors
	 */
	public Constructor[] getConstructors(Class clazz,int count) {
		Constructor[][] byCount=cache.get(clazz,c -> store(c));
		if(count<0 || count>=byCount.length) return null;
		return byCount[count];
	}

	/**
	 * builds the constructor table of a class, indexed by argument count
	 */
	private static Constructor[][] store(Class<?> clazz) {
		Constructor[][] byCount=new Constructor[0][];
		for(Constructor constructor:clazz.getConstructors()) {
			int count=constructor.getParameterTypes().length;
			if(byCount.length<=count) byCount=Arrays.copyOf(byCount,count+1);
			
			Constructor[] same=byCount[count];
			same=same==null?new Constructor[1]:Arrays.copyOf(same,same.length+1);
			same[same.length-1]=constructor;
			byCount[count]=same;
		}
		return byCount;
	}
}
