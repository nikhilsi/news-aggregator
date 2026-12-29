package com.omspark.clearnews.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import java.time.Instant

/**
 * Reads a field leniently: when its shape isn't what the app expects, the field becomes null and the story still
 * shows. The published app can't change quickly if the server's answer ever does.
 */
abstract class OrNull<T : Any>(private val inner: KSerializer<T>) : KSerializer<T?> {
    override val descriptor: SerialDescriptor = inner.nullable.descriptor

    override fun deserialize(decoder: Decoder): T? {
        val json = decoder as JsonDecoder
        val element = json.decodeJsonElement()
        return try {
            json.json.decodeFromJsonElement(inner.nullable, element)
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    override fun serialize(encoder: Encoder, value: T?) = encoder.encodeSerializableValue(inner.nullable, value)
}

object TopicsOrNull : OrNull<List<String>>(ListSerializer(String.serializer()))

object CoverageOrNull : OrNull<List<Coverage>>(ListSerializer(Coverage.serializer()))

object InstantOrNull : OrNull<Instant>(InstantSerializer)

private object InstantSerializer : KSerializer<Instant> {
    override val descriptor = String.serializer().descriptor

    override fun deserialize(decoder: Decoder): Instant =
        try {
            Instant.parse(decoder.decodeString())
        } catch (e: java.time.format.DateTimeParseException) {
            throw IllegalArgumentException(e)
        }

    override fun serialize(encoder: Encoder, value: Instant) = encoder.encodeString(value.toString())
}
