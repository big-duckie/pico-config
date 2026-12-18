/*
 * SPDX-FileCopyrightText: 2026 Big Duckie
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */

package dev.bigduckie.picoconfig.internal;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.toml.TomlFormat;
import dev.bigduckie.picoconfig.api.Comment;
import dev.bigduckie.picoconfig.api.Syncing;

import java.io.StringWriter;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.GenericArrayType;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.WildcardType;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Predicate;

/**
 * Converts between Night Config TOML trees and config POJOs.
 *
 * <p>Fields are read from the class hierarchy up to {@code Object}. A subclass field hides
 * a superclass field with the same name. Static, transient, and synthetic fields are skipped.
 *
 * <p>Supported field types are primitives, boxed numbers, booleans, chars, strings, enums,
 * collections, maps, arrays, {@code Object}, and nested objects with a no-argument
 * constructor. Null values are skipped on write. TOML cannot hold null values or null map
 * keys, so those throw {@link ConfigMappingException} when writing or decoding.
 */
public final class ConfigMapper {
    private static final Predicate<Field> ALL_FIELDS = field -> true;

    private ConfigMapper() {
    }

    /**
     * Reads values from a config tree into matching fields on {@code target}.
     *
     * <p>Fields missing from the tree keep their current value.
     */
    public static void readInto(UnmodifiableConfig source, Object target) {
        readObject(source, target, "", ALL_FIELDS);
    }

    /**
     * Reads values from a config tree into fields accepted by {@code filter}.
     */
    public static void readInto(UnmodifiableConfig source, Object target, Predicate<Field> filter) {
        readObject(source, target, "", filter);
    }

    /**
     * Writes non-null fields from {@code source} into a config tree.
     *
     * <p>Existing entries without a matching field are kept.
     */
    public static void writeInto(CommentedConfig target, Object source) {
        writeObject(target, source, ALL_FIELDS, "");
    }

    /**
     * Writes non-null fields accepted by {@code filter} from {@code source} into a config tree.
     */
    public static void writeInto(CommentedConfig target, Object source, Predicate<Field> filter) {
        writeObject(target, source, filter, "");
    }

    /**
     * Serializes fields accepted by {@code filter} from {@code source} to a TOML string.
     */
    public static String writeToString(Object source, Predicate<Field> filter) {
        CommentedConfig config = TomlFormat.newConfig();
        writeObject(config, source, filter, "");
        StringWriter writer = new StringWriter();
        TomlFormat.instance().createWriter().write(config, writer);
        return writer.toString();
    }

    /**
     * Copies persisted fields from {@code source} to {@code target} by reference.
     *
     * @throws ConfigMappingException if the objects have different classes
     */
    public static void copyState(Object source, Object target) {
        if (source.getClass() != target.getClass()) {
            throw new ConfigMappingException("Cannot copy config state between different classes");
        }

        for (Field field : fieldsOf(source.getClass())) {
            try {
                field.set(target, field.get(source));
            } catch (ReflectiveOperationException e) {
                throw new ConfigMappingException("Failed to copy field '" + field.getName() + "'", e);
            }
        }
    }

    /**
     * Copies fields accepted by {@code filter} from {@code source} to {@code target} using
     * deep copies.
     *
     * @throws ConfigMappingException if the objects have different classes or a field cannot be copied
     */
    public static void copyFilteredState(Object source, Object target, Predicate<Field> filter) {
        if (source.getClass() != target.getClass()) {
            throw new ConfigMappingException("Cannot copy config state between different classes");
        }

        for (Field field : fieldsOf(target.getClass())) {
            if (!filter.test(field)) {
                continue;
            }
            try {
                field.set(target, deepCopyValue(field.get(source)));
            } catch (ReflectiveOperationException | RuntimeException e) {
                throw new ConfigMappingException("Failed to copy field '" + field.getName() + "'", e);
            }
        }
    }

    /**
     * Copies changed synced fields from {@code live} into {@code local}, then restores the
     * server-applied values in {@code live}.
     *
     * @throws ConfigMappingException if the objects have different classes or a field cannot be accessed
     */
    public static void captureSyncedLocalChanges(Object applied, Object live, Object local, Predicate<Field> filter) {
        if (applied.getClass() != live.getClass() || live.getClass() != local.getClass()) {
            throw new ConfigMappingException("Cannot compare config state between different classes");
        }

        for (Field field : fieldsOf(live.getClass())) {
            if (!filter.test(field)) {
                continue;
            }
            try {
                Object appliedValue = field.get(applied);
                Object liveValue = field.get(live);
                if (!deepEquals(appliedValue, liveValue)) {
                    field.set(local, deepCopyValue(liveValue));
                    field.set(live, deepCopyValue(appliedValue));
                }
            } catch (ReflectiveOperationException | RuntimeException e) {
                if (e instanceof ConfigMappingException mappingException) {
                    throw mappingException;
                }
                throw new ConfigMappingException("Failed to capture synced field '" + field.getName() + "'", e);
            }
        }
    }

    /**
     * Returns a deep copy of {@code source}, or {@code null} when {@code source} is null.
     */
    @SuppressWarnings("unchecked")
    public static <T> T deepCopy(T source) {
        if (source == null) {
            return null;
        }
        return (T) deepCopyValue(source);
    }

    /**
     * Compares two config values deeply without requiring nested config classes to override
     * {@code equals}.
     */
    public static boolean deepEquals(Object left, Object right) {
        if (left == right) {
            return true;
        }
        if (left == null || right == null) {
            return false;
        }

        Class<?> leftType = left.getClass();
        Class<?> rightType = right.getClass();
        if (leftType.isArray() || rightType.isArray()) {
            if (!leftType.isArray() || !rightType.isArray()
                    || leftType.getComponentType() != rightType.getComponentType()) {
                return false;
            }
            int length = Array.getLength(left);
            if (length != Array.getLength(right)) {
                return false;
            }
            for (int i = 0; i < length; i++) {
                if (!deepEquals(Array.get(left, i), Array.get(right, i))) {
                    return false;
                }
            }
            return true;
        }
        if (left instanceof Map<?, ?> || right instanceof Map<?, ?>) {
            if (!(left instanceof Map<?, ?> first) || !(right instanceof Map<?, ?> second)) {
                return false;
            }
            if (first.size() != second.size()) {
                return false;
            }
            for (Map.Entry<?, ?> entry : first.entrySet()) {
                if (!second.containsKey(entry.getKey())
                        || !deepEquals(entry.getValue(), second.get(entry.getKey()))) {
                    return false;
                }
            }
            return true;
        }
        if (left instanceof Collection<?> || right instanceof Collection<?>) {
            if (!(left instanceof Collection<?> first) || !(right instanceof Collection<?> second)) {
                return false;
            }
            boolean leftSet = left instanceof Set<?>;
            if (leftSet != (right instanceof Set<?>)) {
                return false;
            }
            if (leftSet) {
                if (first.size() != second.size()) {
                    return false;
                }
                List<Object> unmatched = new ArrayList<>(second);
                for (Object leftElement : first) {
                    int match = -1;
                    for (int i = 0; i < unmatched.size(); i++) {
                        if (deepEquals(leftElement, unmatched.get(i))) {
                            match = i;
                            break;
                        }
                    }
                    if (match < 0) {
                        return false;
                    }
                    unmatched.remove(match);
                }
                return true;
            }
            if (first.size() != second.size()) {
                return false;
            }
            Iterator<?> leftIterator = first.iterator();
            Iterator<?> rightIterator = second.iterator();
            while (leftIterator.hasNext() && rightIterator.hasNext()) {
                if (!deepEquals(leftIterator.next(), rightIterator.next())) {
                    return false;
                }
            }
            return !leftIterator.hasNext() && !rightIterator.hasNext();
        }
        if (isScalarType(leftType) || isScalarType(rightType)) {
            return isScalarType(leftType) && isScalarType(rightType) && left.equals(right);
        }
        if (leftType != rightType) {
            return false;
        }

        for (Field field : fieldsOf(leftType)) {
            try {
                if (!deepEquals(field.get(left), field.get(right))) {
                    return false;
                }
            } catch (ReflectiveOperationException e) {
                throw new ConfigMappingException("Failed to compare field '" + field.getName() + "'", e);
            }
        }
        return true;
    }

    /**
     * Returns a field filter for synced values.
     *
     * <p>A class annotated with {@link Syncing} syncs all persisted fields. Otherwise only
     * fields annotated with {@link Syncing} sync.
     */
    public static Predicate<Field> syncFilter(Object config) {
        if (config.getClass().isAnnotationPresent(Syncing.class)) {
            return ALL_FIELDS;
        }
        return field -> field.isAnnotationPresent(Syncing.class);
    }

    /**
     * Returns whether the config class or any persisted field is annotated with {@link Syncing}.
     */
    public static boolean hasSyncableFields(Object config) {
        if (config.getClass().isAnnotationPresent(Syncing.class)) {
            return true;
        }
        for (Field field : fieldsOf(config.getClass())) {
            if (field.isAnnotationPresent(Syncing.class)) {
                return true;
            }
        }
        return false;
    }

    private static void readObject(UnmodifiableConfig source, Object target, String path, Predicate<Field> filter) {
        for (Field field : fieldsOf(target.getClass())) {
            if (!filter.test(field)) {
                continue;
            }

            List<String> key = List.of(field.getName());
            if (!source.contains(key)) {
                continue;
            }

            String fieldPath = join(path, field.getName());
            try {
                Object existing = field.get(target);
                Object raw = source.getRaw(key);
                if (raw == null) {
                    continue;
                }

                Object decoded = decode(raw, field.getGenericType(), field.getType(), existing, fieldPath);
                field.set(target, decoded);
            } catch (ConfigMappingException e) {
                throw e;
            } catch (ReflectiveOperationException | RuntimeException e) {
                throw new ConfigMappingException("Failed to read config entry '" + fieldPath + "'", e);
            }
        }
    }

    private static Object decode(Object raw, Type genericType, Class<?> targetType, Object existing, String path) {
        if (isScalarType(targetType)) {
            return decodeScalar(raw, targetType, path);
        }

        if (Collection.class.isAssignableFrom(targetType)) {
            return decodeCollection(raw, genericType, targetType, path);
        }

        if (Map.class.isAssignableFrom(targetType)) {
            return decodeMap(raw, genericType, targetType, path);
        }

        if (targetType.isArray()) {
            return decodeArray(raw, genericType, targetType, path);
        }

        if (targetType == Object.class) {
            return decodeUntyped(raw);
        }

        if (!(raw instanceof UnmodifiableConfig config)) {
            throw mismatch(path, "a table", raw);
        }

        Object target = targetType.isInstance(existing)
                ? existing
                : instantiate(targetType, path);
        readObject(config, target, path, ALL_FIELDS);
        return target;
    }

    private static Object decodeScalar(Object raw, Class<?> targetType, String path) {
        if (targetType == boolean.class || targetType == Boolean.class) {
            if (raw instanceof Boolean value) {
                return value;
            }
            throw mismatch(path, "a boolean", raw);
        }

        if (targetType == char.class || targetType == Character.class) {
            if (raw instanceof Character value) {
                return value;
            }
            if (raw instanceof String value && value.length() == 1) {
                return value.charAt(0);
            }
            throw mismatch(path, "a single character", raw);
        }

        if (targetType == String.class) {
            if (raw instanceof String value) {
                return value;
            }
            throw mismatch(path, "a string", raw);
        }

        if (targetType.isEnum()) {
            if (raw instanceof String value) {
                return decodeEnum(targetType, value, path);
            }
            throw mismatch(path, "a string enum constant", raw);
        }

        if (isNumericType(targetType)) {
            if (raw instanceof Character value) {
                raw = (int) value;
            }
            if (!(raw instanceof Number number)) {
                throw mismatch(path, "a number", raw);
            }
            return convertNumber(number, targetType, path);
        }

        throw new ConfigMappingException("Unsupported config type '" + targetType.getName() + "' at " + path);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object decodeEnum(Class<?> targetType, String value, String path) {
        try {
            return Enum.valueOf((Class<? extends Enum>) targetType, value);
        } catch (IllegalArgumentException e) {
            throw new ConfigMappingException("Invalid enum value '" + value + "' for " + targetType.getSimpleName() + " at " + path, e);
        }
    }

    private static Object convertNumber(Number number, Class<?> targetType, String path) {
        if (targetType == float.class || targetType == Float.class) {
            return number.floatValue();
        }
        if (targetType == double.class || targetType == Double.class) {
            return number.doubleValue();
        }

        long value = number.longValue();
        if (targetType == byte.class || targetType == Byte.class) {
            if (value < Byte.MIN_VALUE || value > Byte.MAX_VALUE) {
                throw new ConfigMappingException("Value " + value + " is out of range for byte at " + path);
            }
            return (byte) value;
        }
        if (targetType == short.class || targetType == Short.class) {
            if (value < Short.MIN_VALUE || value > Short.MAX_VALUE) {
                throw new ConfigMappingException("Value " + value + " is out of range for short at " + path);
            }
            return (short) value;
        }
        if (targetType == int.class || targetType == Integer.class) {
            if (value < Integer.MIN_VALUE || value > Integer.MAX_VALUE) {
                throw new ConfigMappingException("Value " + value + " is out of range for int at " + path);
            }
            return (int) value;
        }
        if (targetType == long.class || targetType == Long.class) {
            return value;
        }

        throw new ConfigMappingException("Unsupported numeric type '" + targetType.getName() + "' at " + path);
    }

    private static Object decodeCollection(Object raw, Type genericType, Class<?> targetType, String path) {
        if (!(raw instanceof List<?> rawList)) {
            throw mismatch(path, "an array", raw);
        }

        Type elementType = typeArgument(genericType, 0);
        Class<?> elementClass = classOf(elementType);
        Collection<Object> result = newCollection(targetType, path);

        for (int i = 0; i < rawList.size(); i++) {
            Object element = rawList.get(i);
            if (element == null) {
                throw new ConfigMappingException("TOML does not support null values at " + path + "[" + i + "]");
            }
            result.add(decode(element, elementType, elementClass, null, path + "[" + i + "]"));
        }

        return result;
    }

    @SuppressWarnings("unchecked")
    private static Collection<Object> newCollection(Class<?> collectionType, String path) {
        if (!collectionType.isInterface() && !Modifier.isAbstract(collectionType.getModifiers())) {
            return (Collection<Object>) instantiate(collectionType, path);
        }
        if (Set.class.isAssignableFrom(collectionType)) {
            return new LinkedHashSet<>();
        }
        if (List.class.isAssignableFrom(collectionType) || Collection.class == collectionType) {
            return new ArrayList<>();
        }
        throw new ConfigMappingException("Unsupported collection type '" + collectionType.getName() + "' at " + path);
    }

    private static Object decodeMap(Object raw, Type genericType, Class<?> targetType, String path) {
        if (!(raw instanceof UnmodifiableConfig config)) {
            throw mismatch(path, "a table", raw);
        }

        Type keyType = typeArgument(genericType, 0);
        Type valueType = typeArgument(genericType, 1);
        Class<?> keyClass = classOf(keyType);
        Class<?> valueClass = classOf(valueType);
        validateMapKeyType(keyClass, path);
        Map<Object, Object> result = newMap(targetType, path);

        for (UnmodifiableConfig.Entry entry : config.entrySet()) {
            String keyPath = join(path, entry.getKey());
            Object key = decodeMapKey(entry.getKey(), keyClass, keyPath);
            Object value = decode(entry.getRawValue(), valueType, valueClass, null, keyPath);
            result.put(key, value);
        }

        return result;
    }

    private static Object decodeMapKey(String key, Class<?> keyClass, String path) {
        if (keyClass == Object.class || keyClass == String.class) {
            return key;
        }
        if (keyClass == boolean.class || keyClass == Boolean.class) {
            if ("true".equals(key)) {
                return Boolean.TRUE;
            }
            if ("false".equals(key)) {
                return Boolean.FALSE;
            }
            throw invalidMapKey(key, keyClass, path, null);
        }
        if (keyClass == char.class || keyClass == Character.class) {
            if (key.length() == 1) {
                return key.charAt(0);
            }
            throw invalidMapKey(key, keyClass, path, null);
        }
        if (keyClass.isEnum()) {
            try {
                return decodeEnum(keyClass, key, path);
            } catch (ConfigMappingException e) {
                throw invalidMapKey(key, keyClass, path, e);
            }
        }
        if (isNumericType(keyClass)) {
            if (keyClass == float.class || keyClass == Float.class) {
                try {
                    return Float.parseFloat(key);
                } catch (NumberFormatException e) {
                    throw invalidMapKey(key, keyClass, path, e);
                }
            }
            if (keyClass == double.class || keyClass == Double.class) {
                try {
                    return Double.parseDouble(key);
                } catch (NumberFormatException e) {
                    throw invalidMapKey(key, keyClass, path, e);
                }
            }
            try {
                return convertNumber(Long.parseLong(key), keyClass, path);
            } catch (NumberFormatException e) {
                throw invalidMapKey(key, keyClass, path, e);
            }
        }
        throw new ConfigMappingException("Unsupported config map key type '" + keyClass.getName() + "' at " + path);
    }

    private static void validateMapKeyType(Class<?> keyClass, String path) {
        if (keyClass == Object.class
                || keyClass == String.class
                || keyClass == boolean.class || keyClass == Boolean.class
                || keyClass == char.class || keyClass == Character.class
                || keyClass.isEnum()
                || isNumericType(keyClass)) {
            return;
        }
        throw new ConfigMappingException("Unsupported config map key type '" + keyClass.getName() + "' at " + path
                + ". Supported key types are String, booleans, characters, numbers, enums, and untyped String keys");
    }

    private static ConfigMappingException invalidMapKey(String key, Class<?> keyClass, String path, Throwable cause) {
        return new ConfigMappingException("Invalid " + keyClass.getSimpleName() + " map key '" + key + "' at " + path, cause);
    }

    @SuppressWarnings("unchecked")
    private static Map<Object, Object> newMap(Class<?> mapType, String path) {
        if (!mapType.isInterface() && !Modifier.isAbstract(mapType.getModifiers())) {
            return (Map<Object, Object>) instantiate(mapType, path);
        }
        return new LinkedHashMap<>();
    }

    private static Object decodeArray(Object raw, Type genericType, Class<?> arrayType, String path) {
        if (!(raw instanceof List<?> rawList)) {
            throw mismatch(path, "an array", raw);
        }

        Type elementType = genericType instanceof GenericArrayType arrayTypeGeneric
                ? arrayTypeGeneric.getGenericComponentType()
                : arrayType.getComponentType();
        Class<?> elementClass = classOf(elementType);
        Object array = Array.newInstance(elementClass, rawList.size());
        for (int i = 0; i < rawList.size(); i++) {
            Object element = rawList.get(i);
            if (element == null) {
                throw new ConfigMappingException("TOML does not support null values at " + path + "[" + i + "]");
            }
            Array.set(array, i, decode(element, elementType, elementClass, null, path + "[" + i + "]"));
        }
        return array;
    }

    private static Object decodeUntyped(Object raw) {
        if (raw instanceof UnmodifiableConfig config) {
            Map<String, Object> result = new LinkedHashMap<>();
            for (UnmodifiableConfig.Entry entry : config.entrySet()) {
                result.put(entry.getKey(), decodeUntyped(entry.getRawValue()));
            }
            return result;
        }
        if (raw instanceof List<?> list) {
            List<Object> result = new ArrayList<>(list.size());
            for (Object element : list) {
                result.add(decodeUntyped(element));
            }
            return result;
        }
        return raw;
    }

    private static void writeObject(CommentedConfig table, Object source, Predicate<Field> filter, String path) {
        for (Field field : fieldsOf(source.getClass())) {
            if (!filter.test(field)) {
                continue;
            }

            Object value;
            try {
                value = field.get(source);
            } catch (ReflectiveOperationException e) {
                throw new ConfigMappingException("Failed to read field '" + join(path, field.getName()) + "'", e);
            }

            if (value == null) {
                continue;
            }

            Comment comment = field.getAnnotation(Comment.class);
            String commentText = comment == null || comment.value().isEmpty() ? null : comment.value();
            writeEntry(table, field.getName(), value, field.getGenericType(), join(path, field.getName()), commentText);
        }
    }

    private static void writeEntry(CommentedConfig table, String key, Object value, Type declaredType,
                                   String path, String comment) {
        List<String> keyPath = List.of(key);
        Type valueType = declaredType == null ? value.getClass() : declaredType;

        if (isScalarType(value.getClass())) {
            table.set(keyPath, encodeScalar(value, path));
            setCommentIfAbsent(table, keyPath, comment);
        } else if (value instanceof Map<?, ?> map) {
            writeMap(table, key, map, valueType, path, comment);
        } else if (value instanceof Collection<?> collection) {
            table.set(keyPath, encodeCollection(collection, valueType, path));
            setCommentIfAbsent(table, keyPath, comment);
        } else if (value.getClass().isArray()) {
            table.set(keyPath, encodeArray(value, valueType, path));
            setCommentIfAbsent(table, keyPath, comment);
        } else {
            CommentedConfig subTable = ensureTable(table, key, comment);
            writeObject(subTable, value, ALL_FIELDS, path);
        }
    }

    private static void writeMap(CommentedConfig table, String key, Map<?, ?> map, Type declaredType,
                                 String path, String comment) {
        Class<?> keyClass = classOf(typeArgument(declaredType, 0));
        Type valueType = typeArgument(declaredType, 1);
        validateMapKeyType(keyClass, path);
        CommentedConfig subTable = ensureTable(table, key, comment);
        Set<String> desiredKeys = new LinkedHashSet<>();
        for (Object mapKey : map.keySet()) {
            desiredKeys.add(encodeMapKey(mapKey, keyClass, path));
        }

        List<String> existingKeys = new ArrayList<>();
        for (UnmodifiableConfig.Entry entry : subTable.entrySet()) {
            existingKeys.add(entry.getKey());
        }
        for (String existingKey : existingKeys) {
            if (!desiredKeys.contains(existingKey)) {
                subTable.remove(List.of(existingKey));
            }
        }

        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (entry.getValue() == null) {
                continue;
            }
            String mapKey = encodeMapKey(entry.getKey(), keyClass, path);
            writeEntry(subTable, mapKey, entry.getValue(), valueType, join(path, mapKey), null);
        }
    }

    private static String encodeMapKey(Object key, Class<?> keyClass, String path) {
        if (key == null) {
            throw new ConfigMappingException("TOML does not support null map keys at " + path);
        }
        if (keyClass == Object.class || keyClass == String.class) {
            if (key instanceof String stringKey) {
                return stringKey;
            }
            throw new ConfigMappingException("Map with untyped or String keys at " + path
                    + " must use String keys, but found " + key.getClass().getName());
        }
        if (!keyClass.isInstance(key)) {
            throw new ConfigMappingException("Map key '" + key + "' at " + path
                    + " is not a " + keyClass.getSimpleName());
        }
        if (key instanceof Enum<?> enumKey) {
            return enumKey.name();
        }
        if (key instanceof Character character) {
            return String.valueOf(character);
        }
        if (key instanceof Boolean || key instanceof Number) {
            return key.toString();
        }
        throw new ConfigMappingException("Unsupported config map key type '" + key.getClass().getName()
                + "' at " + path);
    }

    private static CommentedConfig ensureTable(CommentedConfig table, String key, String comment) {
        List<String> keyPath = List.of(key);
        Object existing = table.getRaw(keyPath);
        if (existing instanceof CommentedConfig commented) {
            setCommentIfAbsent(table, keyPath, comment);
            return commented;
        }

        if (existing != null) {
            table.remove(keyPath);
        }

        CommentedConfig subTable = table.createSubConfig();
        table.set(keyPath, subTable);
        setCommentIfAbsent(table, keyPath, comment);
        return subTable;
    }

    private static void setCommentIfAbsent(CommentedConfig table, List<String> path, String comment) {
        if (comment != null && !table.containsComment(path)) {
            table.setComment(path, comment);
        }
    }

    private static List<Object> encodeCollection(Collection<?> collection, Type declaredType, String path) {
        Type elementType = typeArgument(declaredType, 0);
        List<Object> result = new ArrayList<>(collection.size());
        int index = 0;
        for (Object element : collection) {
            if (element == null) {
                throw new ConfigMappingException("TOML does not support null values at " + path + "[" + index + "]");
            }
            result.add(encodeValue(element, elementType, path + "[" + index + "]"));
            index++;
        }
        return result;
    }

    private static List<Object> encodeArray(Object array, Type declaredType, String path) {
        Type elementType;
        if (declaredType instanceof GenericArrayType arrayType) {
            elementType = arrayType.getGenericComponentType();
        } else if (declaredType instanceof Class<?> arrayClass && arrayClass.isArray()) {
            elementType = arrayClass.getComponentType();
        } else {
            elementType = array.getClass().getComponentType();
        }
        int length = Array.getLength(array);
        List<Object> result = new ArrayList<>(length);
        for (int i = 0; i < length; i++) {
            Object element = Array.get(array, i);
            if (element == null) {
                throw new ConfigMappingException("TOML does not support null values at " + path + "[" + i + "]");
            }
            result.add(encodeValue(element, elementType, path + "[" + i + "]"));
        }
        return result;
    }

    private static Object encodeValue(Object value, Type declaredType, String path) {
        if (isScalarType(value.getClass())) {
            return encodeScalar(value, path);
        }
        if (value instanceof Map<?, ?> map) {
            CommentedConfig result = TomlFormat.newConfig();
            Class<?> keyClass = classOf(typeArgument(declaredType, 0));
            Type valueType = typeArgument(declaredType, 1);
            validateMapKeyType(keyClass, path);
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                String key = encodeMapKey(entry.getKey(), keyClass, path);
                if (entry.getValue() == null) {
                    continue;
                }
                writeEntry(result, key, entry.getValue(), valueType, join(path, key), null);
            }
            return result;
        }
        if (value instanceof Collection<?> collection) {
            return encodeCollection(collection, declaredType, path);
        }
        if (value.getClass().isArray()) {
            return encodeArray(value, declaredType, path);
        }

        CommentedConfig result = TomlFormat.newConfig();
        writeObject(result, value, ALL_FIELDS, path);
        return result;
    }

    private static Object encodeScalar(Object value, String path) {
        if (value instanceof Enum<?> enumValue) {
            return enumValue.name();
        }
        if (value instanceof Character character) {
            return String.valueOf(character);
        }
        if (value instanceof Boolean || value instanceof String || value instanceof Number) {
            return value;
        }
        throw new ConfigMappingException("Unsupported config value type '" + value.getClass().getName() + "' at " + path);
    }

    private static Object deepCopyValue(Object value) {
        if (value == null) {
            return null;
        }

        Class<?> type = value.getClass();
        if (isScalarType(type)) {
            return value;
        }

        if (value instanceof Collection<?> collection) {
            Collection<Object> copy = tryInstantiateCollection(type);
            if (copy == null) {
                if (collection instanceof SortedSet<?> sorted) {
                    @SuppressWarnings("unchecked")
                    java.util.Comparator<Object> comparator = (java.util.Comparator<Object>) sorted.comparator();
                    copy = new TreeSet<>(comparator);
                } else if (collection instanceof Set<?>) {
                    copy = new LinkedHashSet<>();
                } else {
                    copy = new ArrayList<>();
                }
            }
            for (Object element : collection) {
                copy.add(deepCopyValue(element));
            }
            return copy;
        }

        if (value instanceof Map<?, ?> map) {
            Map<Object, Object> copy = tryInstantiateMap(type);
            if (copy == null) {
                if (map instanceof SortedMap<?, ?> sorted) {
                    @SuppressWarnings("unchecked")
                    java.util.Comparator<Object> comparator = (java.util.Comparator<Object>) sorted.comparator();
                    copy = new TreeMap<>(comparator);
                } else {
                    copy = new LinkedHashMap<>();
                }
            }
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                copy.put(deepCopyValue(entry.getKey()), deepCopyValue(entry.getValue()));
            }
            return copy;
        }

        if (type.isArray()) {
            int length = Array.getLength(value);
            Object copy = Array.newInstance(type.getComponentType(), length);
            for (int i = 0; i < length; i++) {
                Array.set(copy, i, deepCopyValue(Array.get(value, i)));
            }
            return copy;
        }

        Object copy = instantiate(type, type.getSimpleName());
        for (Field field : fieldsOf(type)) {
            try {
                field.set(copy, deepCopyValue(field.get(value)));
            } catch (ReflectiveOperationException | RuntimeException e) {
                throw new ConfigMappingException("Failed to copy field '" + field.getName() + "'", e);
            }
        }
        return copy;
    }

    @SuppressWarnings("unchecked")
    private static Collection<Object> tryInstantiateCollection(Class<?> type) {
        try {
            if (!type.isInterface() && !Modifier.isAbstract(type.getModifiers())) {
                return (Collection<Object>) type.getDeclaredConstructor().newInstance();
            }
        } catch (ReflectiveOperationException ignored) {
            // Fall back to a standard collection below.
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static Map<Object, Object> tryInstantiateMap(Class<?> type) {
        try {
            if (!type.isInterface() && !Modifier.isAbstract(type.getModifiers())) {
                return (Map<Object, Object>) type.getDeclaredConstructor().newInstance();
            }
        } catch (ReflectiveOperationException ignored) {
            // Fall back to a standard map below.
        }
        return null;
    }

    private static Object instantiate(Class<?> type, String path) {
        if (type.isInterface() || Modifier.isAbstract(type.getModifiers())) {
            throw new ConfigMappingException("Cannot instantiate abstract config type '" + type.getName() + "' at " + path);
        }
        try {
            var constructor = type.getDeclaredConstructor();
            constructor.setAccessible(true);
            return constructor.newInstance();
        } catch (ReflectiveOperationException e) {
            throw new ConfigMappingException("Config type '" + type.getName() + "' at " + path
                    + " must have a no-argument constructor", e);
        }
    }

    private static List<Field> fieldsOf(Class<?> type) {
        List<Class<?>> hierarchy = new ArrayList<>();
        for (Class<?> current = type; current != null && current != Object.class; current = current.getSuperclass()) {
            hierarchy.addFirst(current);
        }

        Map<String, Field> fields = new LinkedHashMap<>();
        for (Class<?> current : hierarchy) {
            for (Field field : current.getDeclaredFields()) {
                int modifiers = field.getModifiers();
                if (Modifier.isStatic(modifiers) || Modifier.isTransient(modifiers) || field.isSynthetic()) {
                    continue;
                }
                field.setAccessible(true);
                fields.put(field.getName(), field);
            }
        }
        return new ArrayList<>(fields.values());
    }

    private static Type typeArgument(Type type, int index) {
        if (type instanceof ParameterizedType parameterized) {
            Type[] arguments = parameterized.getActualTypeArguments();
            if (index < arguments.length) {
                return arguments[index];
            }
        }
        return Object.class;
    }

    private static Class<?> classOf(Type type) {
        if (type instanceof Class<?> clazz) {
            return clazz;
        }
        if (type instanceof ParameterizedType parameterized && parameterized.getRawType() instanceof Class<?> clazz) {
            return clazz;
        }
        if (type instanceof WildcardType wildcard && wildcard.getUpperBounds().length > 0) {
            return classOf(wildcard.getUpperBounds()[0]);
        }
        if (type instanceof GenericArrayType arrayType) {
            Class<?> component = classOf(arrayType.getGenericComponentType());
            return Array.newInstance(component, 0).getClass();
        }
        return Object.class;
    }

    private static boolean isScalarType(Class<?> type) {
        return type.isPrimitive()
                || type == Boolean.class
                || type == Character.class
                || type == String.class
                || type.isEnum()
                || isNumericType(type);
    }

    private static boolean isNumericType(Class<?> type) {
        return type == byte.class || type == Byte.class
                || type == short.class || type == Short.class
                || type == int.class || type == Integer.class
                || type == long.class || type == Long.class
                || type == float.class || type == Float.class
                || type == double.class || type == Double.class;
    }

    private static ConfigMappingException mismatch(String path, String expected, Object actual) {
        return new ConfigMappingException("Expected " + expected + " at " + path + " but found "
                + actual.getClass().getSimpleName());
    }

    private static String join(String path, String name) {
        return path.isEmpty() ? name : path + "." + name;
    }
}
