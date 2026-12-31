package com.bbrownsound.aafviewer.core.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bbrownsound.aafviewer.core.AafFile;
import com.bbrownsound.aafviewer.core.AafObject;
import com.bbrownsound.aafviewer.core.Edits;
import com.bbrownsound.aafviewer.core.Samples;
import com.bbrownsound.aafviewer.core.audio.SoundFormat.Encoding;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Random;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Headers of included sound, also damaged ones. */
class SoundHeaderTest {

  private AafFile file;
  private AafObject wave;
  private AafObject plain;

  @BeforeEach
  void openFile() throws IOException {
    file = AafFile.open(Samples.PCM);
    plain = Edits.all(file, "PCMDescriptor").getFirst();
    wave = file.header();
  }

  @AfterEach
  void closeFile() throws IOException {
    file.close();
  }

  @Test
  void readsWave() throws IOException {
    SoundHeader header = read(wave(1, 2, 48000, 24, 600));
    assertEquals("WAV, 48 kHz, 24-bit, stereo", header.format().describe());
    assertEquals(44, header.offset());
    assertEquals(100, header.frames());
  }

  @Test
  void readsFloatAndTheLongerFormat() throws IOException {
    assertEquals(
        "WAV, 44.1 kHz, 32-bit float, mono", read(wave(3, 1, 44100, 32, 8)).format().describe());
    ByteBuffer longer = ByteBuffer.allocate(40).order(ByteOrder.LITTLE_ENDIAN);
    longer.putShort((short) 0xFFFE).putShort((short) 6).putInt(96000).putInt(0);
    longer.putShort((short) 18).putShort((short) 24).putShort((short) 22).putShort((short) 24);
    longer.putInt(0).putShort((short) 1);
    byte[] data = riff(chunk("fmt ", longer.array()), chunk("data", new byte[36]));
    assertEquals("WAV, 96 kHz, 24-bit, 6 channels", read(data).format().describe());
  }

  @Test
  void skipsOtherChunksAndTheirPadding() throws IOException {
    byte[] data =
        riff(chunk("bext", new byte[603]), format(1, 1, 8000, 8), chunk("data", new byte[5]));
    SoundHeader header = read(data);
    assertEquals(5, header.frames());
    assertEquals(data.length - 6, header.offset());
  }

  @Test
  void theMediaLimitsASizeThatIsLeftOpen() throws IOException {
    byte[] data = wave(1, 1, 8000, 16, 20);
    ByteBuffer.wrap(data).putInt(40, -1);
    assertEquals(10, read(data).frames());
  }

  @ParameterizedTest
  @CsvSource({
    "NONE, 16, 'AIFF, 44.1 kHz, 16-bit, stereo', true",
    "sowt, 16, 'AIFF, 44.1 kHz, 16-bit, stereo', false",
    "fl32, 32, 'AIFF, 44.1 kHz, 32-bit float, stereo', true"
  })
  void readsAiff(String type, int bits, String description, boolean bigEndian) throws IOException {
    SoundHeader header = read(aiff("AIFC", type, bits, 4, 48));
    assertEquals(description, header.format().describe());
    assertEquals(bigEndian, header.format().bigEndian());
    assertEquals(48 / header.format().frameBytes(), header.frames());
  }

  @Test
  void theFirstAiffHasNoCompressionType() throws IOException {
    assertEquals(
        "AIFF, 44.1 kHz, 24-bit, stereo", read(aiff("AIFF", "", 24, 0, 48)).format().describe());
  }

  @Test
  void samplesWithoutAHeaderNeedTheirDescriptor() throws IOException {
    SoundHeader header = read(new byte[1793], plain);
    assertEquals("plain samples, 11.025 kHz, 8-bit, mono", header.format().describe());
    assertEquals(1793, header.frames());
    assertEquals(0, header.offset());

    // Applications pad the media, and give its length in units such as frames.
    Edits.setRational(plain, "SampleRate", 25, 1);
    Edits.set(plain, "Length", 2L);
    assertEquals(882, read(new byte[1793], plain).frames());
  }

  @Test
  void namesWhatItCannotPlay() {
    assertEquals("it is compressed as ADPCM", refusal(wave(2, 1, 8000, 4, 8)));
    assertEquals("it is compressed as MPEG audio", refusal(wave(0x55, 2, 48000, 0, 8)));
    assertEquals("it is compressed as WAV type 1234", refusal(wave(1234, 2, 48000, 0, 8)));
    assertEquals("it is compressed as ima4", refusal(aiff("AIFC", "ima4", 16, 0, 8)));
    byte[] mxf = new byte[100];
    System.arraycopy(new byte[] {6, 14, 43, 52, 2, 5, 1, 1}, 0, mxf, 0, 8);
    assertTrue(refusal(mxf).startsWith("it is wrapped as MXF"));
    assertEquals("it is not WAV, AIFF or plain samples", refusal(new byte[100]));
  }

  @Test
  void refusesNumbersThatCannotBeTrue() {
    assertEquals("its description is damaged", refusal(wave(1, 0, 48000, 16, 8)));
    assertEquals("its description is damaged", refusal(wave(1, 65000, 48000, 16, 8)));
    assertEquals("its description is damaged", refusal(wave(1, 1, -1, 16, 8)));
    assertEquals("the app does not read samples of 64 bits", refusal(wave(1, 1, 48000, 64, 8)));
    Edits.set(plain, "Channels", -1);
    assertThrows(UnplayableException.class, () -> read(new byte[100], plain));
    Edits.set(plain, "Channels", 2);
    assertThrows(UnplayableException.class, () -> read(new byte[100], plain));
  }

  @Test
  void refusesHeadersWithoutSound() {
    assertTrue(refusal(riff()).contains("no sound"));
    assertTrue(refusal(riff(chunk("data", new byte[8]))).contains("no sound"));
    assertTrue(refusal(riff(chunk("fmt ", new byte[4]))).contains("damaged"));
    byte[] far = riff(chunk("junk", new byte[8]));
    ByteBuffer.wrap(far).putInt(16, -1);
    assertTrue(refusal(far).contains("damaged"));
  }

  @Test
  void readsSamplesOfEverySize() {
    assertEquals(0, format(8, Encoding.UNSIGNED, false).sample(bytes(0x80), 0));
    assertEquals(-1, format(8, Encoding.UNSIGNED, false).sample(bytes(0), 0));
    assertEquals(-0.5, format(8, Encoding.SIGNED, true).sample(bytes(0xC0), 0));
    assertEquals(0.5, format(16, Encoding.SIGNED, false).sample(bytes(0, 0x40), 0));
    assertEquals(0.5, format(16, Encoding.SIGNED, true).sample(bytes(0x40, 0), 0));
    assertEquals(-0.25, format(24, Encoding.SIGNED, false).sample(bytes(9, 0, 0, 0xE0), 1));
    assertEquals(-0.25, format(24, Encoding.SIGNED, true).sample(bytes(0xE0, 0, 0), 0));
    assertEquals(0.5, format(32, Encoding.SIGNED, true).sample(bytes(0x40, 0, 0, 0), 0));
    // 0.5, something louder than the loudest, and something that is not a number.
    assertEquals(0.5, format(32, Encoding.FLOAT, true).sample(bytes(0x3F, 0, 0, 0), 0));
    assertEquals(1, format(32, Encoding.FLOAT, true).sample(bytes(0x7F, 0, 0, 0), 0));
    assertEquals(0, format(32, Encoding.FLOAT, true).sample(bytes(0x7F, 0xFF, 0, 0), 0));
  }

  @ParameterizedTest
  @ValueSource(ints = {1, 2})
  void survivesRandomDamage(int seed) {
    byte[][] originals = {
      wave(1, 2, 48000, 24, 60), aiff("AIFC", "NONE", 16, 0, 48), aiff("AIFF", "", 8, 0, 48)
    };
    Random random = new Random(seed);
    for (int round = 0; round < 5000; round++) {
      byte[] data = originals[round % originals.length].clone();
      for (int i = 0; i < 1 + random.nextInt(6); i++) {
        data[12 + random.nextInt(data.length - 12)] = (byte) random.nextInt();
      }
      assertTimeoutPreemptively(
          Duration.ofSeconds(5),
          () -> {
            try {
              SoundHeader header = read(data);
              assertTrue(header.frames() >= 0);
              assertTrue(
                  header.frames() == 0
                      || header.offset() + header.frames() * header.format().frameBytes()
                          <= data.length);
            } catch (UnplayableException e) {
              assertFalse(e.getMessage().isBlank());
            }
          });
    }
  }

  private SoundHeader read(byte[] data) throws IOException {
    return read(data, wave);
  }

  private static SoundHeader read(byte[] data, AafObject descriptor) throws IOException {
    return SoundHeader.read(new ByteArrayInputStream(data), data.length, descriptor);
  }

  private String refusal(byte[] data) {
    return assertThrows(UnplayableException.class, () -> read(data)).getMessage();
  }

  private static SoundFormat format(int bits, Encoding encoding, boolean bigEndian) {
    return new SoundFormat("test", 48000, 1, bits, encoding, bigEndian);
  }

  private static byte[] bytes(int... values) {
    byte[] data = new byte[values.length];
    for (int i = 0; i < data.length; i++) {
      data[i] = (byte) values[i];
    }
    return data;
  }

  private static byte[] wave(int tag, int channels, int rate, int bits, int size) {
    return riff(format(tag, channels, rate, bits), chunk("data", new byte[size]));
  }

  private static byte[] format(int tag, int channels, int rate, int bits) {
    int block = channels * ((bits + 7) / 8);
    ByteBuffer out = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN);
    out.putShort((short) tag).putShort((short) channels).putInt(rate).putInt(rate * block);
    return chunk("fmt ", out.putShort((short) block).putShort((short) bits).array());
  }

  private static byte[] riff(byte[]... chunks) {
    return form("RIFF", "WAVE", ByteOrder.LITTLE_ENDIAN, chunks);
  }

  private static byte[] aiff(String kind, String type, int bits, int offset, int size) {
    ByteBuffer common = ByteBuffer.allocate(18 + type.length());
    common.putShort((short) 2).putInt(0).putShort((short) bits);
    // 44100 as a floating point number of ten bytes.
    common.putShort((short) 0x400E).putLong(0xAC44000000000000L).put(ascii(type));
    ByteBuffer sound = ByteBuffer.allocate(8 + offset + size).putInt(offset);
    return form(
        "FORM",
        kind,
        ByteOrder.BIG_ENDIAN,
        chunk("COMM", common.array(), ByteOrder.BIG_ENDIAN),
        chunk("SSND", sound.array(), ByteOrder.BIG_ENDIAN));
  }

  private static byte[] form(String outer, String inner, ByteOrder order, byte[]... chunks) {
    ByteBuffer out = ByteBuffer.allocate(4096).order(order).put(ascii(outer)).putInt(4088);
    out.put(ascii(inner));
    for (byte[] chunk : chunks) {
      out.put(chunk);
    }
    byte[] data = new byte[out.position()];
    out.flip().get(data);
    return data;
  }

  private static byte[] chunk(String name, byte[] content) {
    return chunk(name, content, ByteOrder.LITTLE_ENDIAN);
  }

  private static byte[] chunk(String name, byte[] content, ByteOrder order) {
    int padded = content.length + (content.length & 1);
    ByteBuffer out = ByteBuffer.allocate(8 + padded).order(order).put(ascii(name));
    return out.putInt(content.length).put(content).array();
  }

  private static byte[] ascii(String text) {
    return text.getBytes(StandardCharsets.US_ASCII);
  }
}
