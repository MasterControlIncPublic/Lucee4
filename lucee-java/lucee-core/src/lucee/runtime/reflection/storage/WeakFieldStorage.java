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

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * Field Storage Class
 */
public final class WeakFieldStorage {
	private final ClassCache<Map<String,Field[]>> cache=new ClassCache<Map<String,Field[]>>();
	
	/**
	 * returns all fields matching given criteria or null if field does exist
	 * @param clazz clazz to get field from
	 * @param fieldname Name of the Field to get
	 * @return matching Fields as Array
	 */
	public Field[] getFields(Class clazz,String fieldname) {
		return cache.get(clazz,c -> store(c)).get(fieldname);
	}

	/**
	 * builds the field table of a class, indexed by field name
	 */
	private static Map<String,Field[]> store(Class<?> clazz) {
		Map<String,Field[]> fieldsMap=new HashMap<String,Field[]>();
		for(Field field:clazz.getFields()) {
			Field[] same=fieldsMap.get(field.getName());
			if(same==null) same=new Field[1];
			else {
				for(Field earlier:same) earlier.setAccessible(true);
				same=Arrays.copyOf(same,same.length+1);
			}
			same[same.length-1]=field;
			fieldsMap.put(field.getName(),same);
		}
		return fieldsMap;
	}
}
