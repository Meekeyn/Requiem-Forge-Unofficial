package ua.meekeyn.requiemunofficial.common.compat;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.jetbrains.annotations.Nullable;
import ua.meekeyn.requiemunofficial.RequiemUnofficial;

/**
 * Виклики чужих модів без залежності під час компіляції. Відсутній член або виняток не кидається далі:
 * він один раз потрапляє в журнал, а виклик повертає «не вдалося».
 */
public final class CompatReflection {

    private static final Map<String, Optional<Method>> METHODS = new ConcurrentHashMap<>();
    private static final Map<String, Optional<Field>> FIELDS = new ConcurrentHashMap<>();
    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

    private CompatReflection() {
    }

    /** Викликає метод об'єкта, зокрема закритий або успадкований; true, якщо виклик завершився. */
    public static boolean call(Object owner, String method, Object... args) {
        return invoke(owner.getClass(), owner, method, args) != null;
    }

    /** Значення, яке повернув метод; null, якщо не вдалося або метод повернув null. */
    @Nullable
    public static Object get(Object owner, String method, Object... args) {
        Optional<Object> result = invoke(owner.getClass(), owner, method, args);
        return result == null ? null : result.orElse(null);
    }

    public static boolean callStatic(String className, String method, Object... args) {
        Class<?> type = find(className);
        return type != null && invoke(type, null, method, args) != null;
    }

    @Nullable
    public static Object getStatic(String className, String method, Object... args) {
        Class<?> type = find(className);
        Optional<Object> result = type == null ? null : invoke(type, null, method, args);
        return result == null ? null : result.orElse(null);
    }

    /** Поле об'єкта або статичне поле його класу чи предків (наприклад ANIMATION_BITE). */
    @Nullable
    public static Object field(Object owner, String name) {
        return readField(owner.getClass(), owner, name);
    }

    @Nullable
    public static Object staticField(String className, String name) {
        Class<?> type = find(className);
        return type == null ? null : readField(type, null, name);
    }

    public static boolean setField(Object owner, String name, @Nullable Object value) {
        Field field = findField(owner.getClass(), name);
        if (field == null) {
            return false;
        }
        try {
            field.set(owner, value);
            return true;
        } catch (IllegalAccessException | IllegalArgumentException exception) {
            report(owner.getClass().getName() + '.' + name, exception);
            return false;
        }
    }

    @Nullable
    private static Class<?> find(String className) {
        try {
            return Class.forName(className);
        } catch (ClassNotFoundException | LinkageError exception) {
            report(className, exception);
            return null;
        }
    }

    /** null означає невдачу; порожній Optional — метод повернув null або void. */
    @Nullable
    private static Optional<Object> invoke(Class<?> type, @Nullable Object owner, String name, Object[] args) {
        StringBuilder key = new StringBuilder(type.getName()).append('#').append(name);
        for (Object arg : args) {
            key.append(',').append(arg == null ? "null" : arg.getClass().getName());
        }
        String id = key.toString();
        Optional<Method> method = METHODS.computeIfAbsent(id, unused -> findMethod(type, name, args));
        if (method.isEmpty()) {
            report(id, new NoSuchMethodException(id));
            return null;
        }
        try {
            return Optional.ofNullable(method.get().invoke(owner, args));
        } catch (InvocationTargetException exception) {
            report(id, exception.getCause());
            return null;
        } catch (IllegalAccessException | IllegalArgumentException exception) {
            report(id, exception);
            return null;
        }
    }

    private static Optional<Method> findMethod(Class<?> type, String name, Object[] args) {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            for (Method method : current.getDeclaredMethods()) {
                if (method.getName().equals(name) && !method.isBridge() && accepts(method.getParameterTypes(), args)) {
                    method.setAccessible(true);
                    return Optional.of(method);
                }
            }
        }
        // Методи за замовчуванням інтерфейсів (IAnimatedEntity тощо).
        for (Method method : type.getMethods()) {
            if (method.getName().equals(name) && accepts(method.getParameterTypes(), args)) {
                method.setAccessible(true);
                return Optional.of(method);
            }
        }
        return Optional.empty();
    }

    private static boolean accepts(Class<?>[] parameters, Object[] args) {
        if (parameters.length != args.length) {
            return false;
        }
        for (int i = 0; i < args.length; i++) {
            Class<?> boxed = parameters[i].isPrimitive()
                    ? java.lang.invoke.MethodType.methodType(parameters[i]).wrap().returnType() : parameters[i];
            if (args[i] == null ? parameters[i].isPrimitive() : !boxed.isInstance(args[i])) {
                return false;
            }
        }
        return true;
    }

    @Nullable
    private static Object readField(Class<?> type, @Nullable Object owner, String name) {
        Field field = findField(type, name);
        if (field == null) {
            return null;
        }
        try {
            return field.get(owner);
        } catch (IllegalAccessException | IllegalArgumentException | NullPointerException exception) {
            report(type.getName() + '.' + name, exception);
            return null;
        }
    }

    @Nullable
    private static Field findField(Class<?> type, String name) {
        String id = type.getName() + '.' + name;
        Optional<Field> field = FIELDS.computeIfAbsent(id, unused -> {
            for (Class<?> current = type; current != null; current = current.getSuperclass()) {
                try {
                    Field found = current.getDeclaredField(name);
                    found.setAccessible(true);
                    return Optional.of(found);
                } catch (NoSuchFieldException ignored) {
                    // Шукаємо далі в предках.
                }
            }
            for (Class<?> current = type; current != null; current = current.getSuperclass()) {
                for (Class<?> parent : current.getInterfaces()) {
                    try {
                        return Optional.of(parent.getField(name));
                    } catch (NoSuchFieldException ignored) {
                        // Шукаємо далі в інтерфейсах.
                    }
                }
            }
            return Optional.empty();
        });
        if (field.isEmpty()) {
            report(id, new NoSuchFieldException(id));
        }
        return field.orElse(null);
    }

    private static void report(String what, Throwable cause) {
        if (REPORTED.add(what)) {
            RequiemUnofficial.LOGGER.error("Mod integration call failed: {}; further failures are not logged",
                    what, cause);
        }
    }
}
