package io.admesh.sdk.internal

import java.lang.reflect.InvocationHandler
import java.lang.reflect.Proxy

internal object CallbackProxy {
    fun create(interfaceName: String, handler: (method: String, args: Array<out Any?>?) -> Any?): Any? {
        val clazz = Reflect.classOrNull(interfaceName) ?: return null
        if (!clazz.isInterface) return null
        return Proxy.newProxyInstance(clazz.classLoader, arrayOf(clazz), InvocationHandler { _, method, args ->
            when (method.name) {
                "toString" -> "AdMeshProxy(${clazz.simpleName})"
                "hashCode" -> System.identityHashCode(clazz)
                "equals" -> false
                else -> handler(method.name, args)
            }
        })
    }

    fun createAny(interfaceNames: List<String>, handler: (method: String, args: Array<out Any?>?) -> Any?): Any? {
        val classes = interfaceNames.mapNotNull { Reflect.classOrNull(it) }.filter { it.isInterface }
        if (classes.isEmpty()) return null
        return Proxy.newProxyInstance(classes.first().classLoader, classes.toTypedArray(), InvocationHandler { _, method, args ->
            when (method.name) {
                "toString" -> "AdMeshProxy"
                "hashCode" -> 0
                "equals" -> false
                else -> handler(method.name, args)
            }
        })
    }
}
