package top.csituka.youzaiworldcore.client.netmusic;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import javax.sound.sampled.AudioFormat;
import javazoom.jl.decoder.Bitstream;
import javazoom.jl.decoder.Decoder;
import javazoom.jl.decoder.Header;
import javazoom.jl.decoder.JavaLayerException;
import javazoom.jl.decoder.SampleBuffer;
import org.jflac.FLACDecoder;
import org.jflac.metadata.StreamInfo;
import org.jflac.util.ByteData;

/** 将音乐服务常见的 MP3 和 FLAC 格式逐帧解码为 16 位 PCM。 */
interface MusicDecoder extends AutoCloseable {
    record Pcm(short[] samples, int count, int rate, int channels) {
        AudioFormat format() { return new AudioFormat(rate, 16, channels, true, false); }
        int frames() { return count / channels; }
    }

    Pcm read() throws IOException;

    @Override
    void close() throws IOException;

    static MusicDecoder open(byte[] audio) throws IOException {
        if (audio.length < 4) throw new IOException("音频数据不完整");
        ByteArrayInputStream stream = new ByteArrayInputStream(audio);
        boolean flac = new String(audio, 0, 4, StandardCharsets.US_ASCII).equals("fLaC");
        return flac ? new Flac(stream) : new Mp3(stream);
    }

    final class Mp3 implements MusicDecoder {
        private final Bitstream bits;
        private final Decoder decoder = new Decoder();

        Mp3(ByteArrayInputStream input) { bits = new Bitstream(input); }

        @Override
        public Pcm read() throws IOException {
            try {
                Header frame = bits.readFrame();
                if (frame == null) return null;
                try {
                    SampleBuffer pcm = (SampleBuffer) decoder.decodeFrame(frame, bits);
                    return new Pcm(pcm.getBuffer(), pcm.getBufferLength(), pcm.getSampleFrequency(), pcm.getChannelCount());
                } finally {
                    bits.closeFrame();
                }
            } catch (JavaLayerException e) {
                throw new IOException("无法解码 MP3 音频", e);
            }
        }

        @Override
        public void close() throws IOException {
            try {
                bits.close();
            } catch (JavaLayerException e) {
                throw new IOException("无法关闭音频流", e);
            }
        }
    }

    final class Flac implements MusicDecoder {
        private final FLACDecoder decoder;
        private final StreamInfo format;
        private ByteData bytes;
        private short[] samples = new short[0];

        Flac(ByteArrayInputStream input) throws IOException {
            decoder = new FLACDecoder(input);
            format = decoder.readStreamInfo();
            decoder.readMetadata(format);
            if (format.getChannels() > 2 || format.getChannels() < 1 || format.getSampleRate() <= 0
                    || (format.getBitsPerSample() != 8 && format.getBitsPerSample() != 16
                        && format.getBitsPerSample() != 24)) {
                throw new IOException("此 FLAC 音频格式不受支持");
            }
        }

        @Override
        public Pcm read() throws IOException {
            var frame = decoder.readNextFrame();
            if (frame == null) return null;
            bytes = decoder.decodeFrame(frame, bytes);
            int width = format.getBitsPerSample() / 8;
            int count = bytes.getLen() / width;
            if (count > samples.length) samples = new short[count];
            byte[] data = bytes.getData();
            for (int i = 0, offset = 0; i < count; i++, offset += width) {
                samples[i] = switch (width) {
                    case 1 -> (short) (((data[offset] & 0xff) - 128) << 8);
                    case 2 -> (short) ((data[offset + 1] << 8) | (data[offset] & 0xff));
                    default -> (short) ((data[offset + 2] << 8) | (data[offset + 1] & 0xff));
                };
            }
            return new Pcm(samples, count, format.getSampleRate(), format.getChannels());
        }

        @Override
        public void close() {
            // 输入仅是内存中的音频缓冲。
        }
    }
}
