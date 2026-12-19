package io.admesh.sdk.internal

internal object Reflect {
    fun classOrNull(name: String): Class<*>? = try {
        Class.forName(name)
    } catch (_: Throwable) {
        null
    }

    fun exists(vararg names: String): Boolean = names.any { classOrNull(it) != null }

    fun firstClass(vararg names: String): Class<*>? =
        names.firstNotNullOfOrNull { classOrNull(it) }

    fun newInstance(className: String, vararg args: Any?): Any? {
        val clazz = classOrNull(className) ?: return null
        return newInstance(clazz, *args)
    }

    fun newInstance(clazz: Class<*>, vararg args: Any?): Any? {
        return try {
            val ctor = clazz.constructors.firstOrNull { constructor ->
                constructor.parameterTypes.size == args.size &&
                    constructor.parameterTypes.indices.all { index ->
                        val arg = args[index]
                        arg == null || wrap(constructor.parameterTypes[index]).isInstance(arg)
                    }
            } ?: return null
            ctor.isAccessible = true
            ctor.newInstance(*args)
        } catch (t: Throwable) {
            AdMeshLog.w("Reflect newInstance failed: ${clazz.name}", t)
            null
        }
    }

    fun call(target: Any?, method: String, vararg args: Any?): Any? {
        if (target == null) return null
        return try {
            val clazz = if (target is Class<*>) target else target.javaClass
            val receiver = if (target is Class<*>) null else target
            val match = clazz.methods.firstOrNull { candidate ->
                candidate.name == method && candidate.parameterTypes.size == args.size
            } ?: clazz.declaredMethods.firstOrNull { candidate ->
                candidate.name == method && candidate.parameterTypes.size == args.size
            } ?: return null
            match.isAccessible = true
            match.invoke(receiver, *args)
        } catch (t: Throwable) {
            AdMeshLog.w("Reflect call $method failed", t)
            null
        }
    }

    fun callStatic(className: String, method: String, vararg args: Any?): Any? {
        val clazz = classOrNull(className) ?: return null
        return call(clazz, method, *args)
    }

    fun get(target: Any?, field: String): Any? {
        if (target == null) return null
        return try {
            val f = target.javaClass.getField(field)
            f.get(target)
        } catch (_: Throwable) {
            try {
                val f = target.javaClass.getDeclaredField(field)
                f.isAccessible = true
                f.get(target)
            } catch (t: Throwable) {
                AdMeshLog.w("Reflect get $field failed", t)
                null
            }
        }
    }

    private fun wrap(type: Class<*>): Class<*> = when (type) {
        java.lang.Boolean.TYPE -> java.lang.Boolean::class.java
        java.lang.Integer.TYPE -> java.lang.Integer::class.java
        java.lang.Long.TYPE -> java.lang.Long::class.java
        java.lang.Double.TYPE -> java.lang.Double::class.java
        java.lang.Float.TYPE -> java.lang.Float::class.java
        else -> type
    }
}
