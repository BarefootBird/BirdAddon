package com.barefootbird.birdaddon.core.settings

import com.barefootbird.birdaddon.core.Color
import com.barefootbird.birdaddon.core.Module
import com.google.gson.JsonElement
import com.google.gson.JsonPrimitive
import kotlin.math.round
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.properties.PropertyDelegateProvider
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/**
 * A module setting. Declare one as a delegated property inside a [Module]:
 * `private val enabled by BooleanSetting("Name", true, "Description")`.
 */
abstract class Setting<T>(val name: String, val description: String) :
    ReadWriteProperty<Module, T>, PropertyDelegateProvider<Module, ReadWriteProperty<Module, T>> {

    abstract val default: T
    abstract var value: T

    /** Hides the setting in the config screen while this returns false. */
    var visibility: (() -> Boolean)? = null
    val isVisible: Boolean get() = visibility?.invoke() != false

    fun reset() {
        value = default
    }

    /** The saved form of this setting, or null if it isn't saved. */
    open fun write(): JsonElement? = null

    open fun read(element: JsonElement) {}

    override fun provideDelegate(thisRef: Module, property: KProperty<*>): ReadWriteProperty<Module, T> = thisRef.registerSetting(this)
    override fun getValue(thisRef: Module, property: KProperty<*>): T = value
    override fun setValue(thisRef: Module, property: KProperty<*>, value: T) {
        this.value = value
    }
}

/** Only shows this setting in the config screen while [dependency] returns true. */
fun <S : Setting<*>> S.withDependency(dependency: () -> Boolean): S = apply { visibility = dependency }

class BooleanSetting(
    name: String,
    override val default: Boolean = false,
    desc: String,
) : Setting<Boolean>(name, desc) {
    override var value: Boolean = default

    override fun write(): JsonElement = JsonPrimitive(value)
    override fun read(element: JsonElement) {
        value = element.asBoolean
    }
}

@Suppress("UNCHECKED_CAST")
class NumberSetting<E>(
    name: String,
    override val default: E,
    range: ClosedFloatingPointRange<Double>,
    increment: Number = 1,
    desc: String,
    val unit: String = "",
) : Setting<E>(name, desc) where E : Number, E : Comparable<E> {

    constructor(name: String, default: E, range: IntRange, increment: Number = 1, desc: String, unit: String = "") :
        this(name, default, range.first.toDouble()..range.last.toDouble(), increment, desc, unit)

    val min = range.start
    val max = range.endInclusive
    private val step = increment.toDouble()

    private var current = default

    /** Values are rounded to the increment and clamped to the range. */
    override var value: E
        get() = current
        set(value) {
            current = (round(value.toDouble() / step) * step).coerceIn(min, max).asE()
        }

    init {
        value = default
    }

    /** Position in the range from 0 to 1, for sliders. */
    var percent: Float
        get() = ((value.toDouble() - min) / (max - min)).toFloat()
        set(percent) {
            value = (min + percent.coerceIn(0f, 1f) * (max - min)).asE()
        }

    val display: String
        get() {
            val v = value.toDouble()
            return if (v % 1.0 == 0.0) "${v.toInt()}$unit" else "${(v * 100).roundToInt() / 100.0}$unit"
        }

    private fun Double.asE(): E = when (default) {
        is Int -> roundToInt()
        is Long -> roundToLong()
        is Float -> toFloat()
        else -> this
    } as E

    override fun write(): JsonElement = JsonPrimitive(value)
    override fun read(element: JsonElement) {
        value = element.asDouble.asE()
    }
}

/** "FILLED_OUTLINE" -> "Filled Outline", unless the enum overrides toString. */
val Enum<*>.label: String
    get() = toString().takeIf { it != name }
        ?: name.split('_').joinToString(" ") { part -> part.lowercase().replaceFirstChar { it.uppercase() } }

class SelectorSetting<E : Enum<E>>(
    name: String,
    override val default: E,
    desc: String,
    val options: List<E> = default.declaringJavaClass.enumConstants.asList(),
) : Setting<E>(name, desc) {
    override var value: E = default

    fun cycle(steps: Int = 1) {
        value = options[(options.indexOf(value) + steps).mod(options.size)]
    }

    override fun write(): JsonElement = JsonPrimitive(value.name)
    override fun read(element: JsonElement) {
        val saved = element.asString
        value = options.firstOrNull { it.name == saved }
            ?: options.firstOrNull { it.label.equals(saved, ignoreCase = true) }
            ?: return
    }
}

class StringSetting(
    name: String,
    override val default: String = "",
    val length: Int = 32,
    desc: String,
    val placeholder: String = "",
) : Setting<String>(name, desc) {
    private var text = default

    /** Values longer than [length] are ignored. */
    override var value: String
        get() = text
        set(value) {
            if (value.length <= length) text = value
        }

    override fun write(): JsonElement = JsonPrimitive(value)
    override fun read(element: JsonElement) {
        value = element.asString
    }
}

class ColorSetting(
    name: String,
    override val default: Color,
    val allowAlpha: Boolean = false,
    desc: String,
) : Setting<Color>(name, desc) {
    override var value: Color = default

    /** RRGGBB, or RRGGBBAA if [allowAlpha]. */
    var hex: String
        get() = value.hex(allowAlpha)
        set(hex) {
            val digits = hex.filter { it.isDigit() || it.lowercaseChar() in 'a'..'f' }
            if (digits.length == (if (allowAlpha) 8 else 6)) value = Color(digits.padEnd(8, 'F'))
        }

    // Saved as "#RRGGBBAA", the same as Odin did.
    override fun write(): JsonElement = JsonPrimitive("#${value.hex(true)}")
    override fun read(element: JsonElement) {
        value = Color(element.asString.removePrefix("#").padEnd(8, 'F'))
    }
}

/** A button in the config screen. Not saved. */
class ActionSetting(
    name: String,
    desc: String,
    override val default: () -> Unit = {},
) : Setting<() -> Unit>(name, desc) {
    override var value: () -> Unit = default
}
