package com.omni.app.ui.player.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class EqualizerAudioProcessor(private val equalizer: PcmEqualizer) : BaseAudioProcessor() {
    override fun onConfigure(
        inputAudioFormat: AudioProcessor.AudioFormat
    ): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        equalizer.configure(inputAudioFormat.sampleRate, inputAudioFormat.channelCount)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val bytes = inputBuffer.remaining()
        val output = replaceOutputBuffer(bytes).order(ByteOrder.nativeOrder())
        inputBuffer.order(ByteOrder.nativeOrder())
        equalizer.beginBuffer()
        while (inputBuffer.remaining() >= inputAudioFormat.bytesPerFrame) {
            for (channel in 0 until inputAudioFormat.channelCount) {
                output.putShort(equalizer.process(inputBuffer.short, channel))
            }
        }
        output.flip()
    }

    override fun onFlush() {
        equalizer.reset()
    }
}
