package com.bbrownsound.aafviewer.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class AafFileTest {

  static List<Path> samples() {
    return Samples.healthy();
  }

  @ParameterizedTest
  @MethodSource("samples")
  void understandsEverythingInTheSamples(Path sample) throws IOException {
    try (AafFile file = AafFile.open(sample)) {
      assertEquals(List.of(), file.problems());
      for (AafObject object : Samples.tree(file.root())) {
        assertTrue(object.classDef().isPresent(), object::className);
        for (AafProperty property : object.properties()) {
          assertTrue(property.definition().isPresent(), property::name);
          if (property.value() instanceof AafValue.References references) {
            references.targets().forEach(r -> assertNotNull(r.target(), property::toString));
          }
        }
      }
    }
  }

  @Test
  void readsARealProject() throws IOException {
    try (AafFile file = AafFile.open(Samples.MULTITRACK)) {
      assertEquals(27, file.mobs().size());
      AafObject writer = file.header().children("IdentificationList").getFirst();
      assertEquals("Avid Media Composer 8.6.3.43955", writer.text("ProductName").orElseThrow());

      AafObject timeline =
          file.mobs().stream().filter(m -> m.isA("CompositionMob")).findFirst().orElseThrow();
      assertEquals("OTIO TEST - multitrack.Exported.01", timeline.text("Name").orElseThrow());
      AafObject timecode =
          Samples.tree(timeline).stream()
              .filter(o -> o.className().equals("Timecode"))
              .findFirst()
              .orElseThrow();
      assertTrue(timecode.isA("Component"));
      assertFalse(timecode.isA("Mob"));
      assertEquals(new AafValue.IntegerValue(86400, true), timecode.value("Start").orElseThrow());
      assertEquals(
          "DataDefinition \"Timecode\"", timecode.value("DataDefinition").orElseThrow().toString());
    }
  }

  @Test
  void readsBothByteOrdersAlike() throws IOException {
    try (AafFile little = AafFile.open(Samples.converted("AVID_Newscutter_sequence_le"));
        AafFile big = AafFile.open(Samples.converted("AVID_Newscutter_sequence_be"))) {
      assertEquals(InfoDumperText.actual(little).size(), InfoDumperText.actual(big).size());
    }
  }

  @Test
  void opensEmbeddedMedia() throws IOException {
    try (AafFile file = AafFile.open(Samples.generated("axExample"))) {
      AafObject essence =
          file.header().children("Content").getFirst().children("EssenceData").getFirst();
      var stream =
          assertInstanceOf(AafValue.StreamValue.class, essence.value("Data").orElseThrow());
      try (var in = stream.open()) {
        byte[] bytes = in.readAllBytes();
        assertEquals(stream.size(), bytes.length);
        assertTrue(bytes.length > 0);
      }
    }
  }

  @Test
  void readsVendorTypes() throws IOException {
    try (AafFile file = AafFile.open(Samples.converted("testExtEnum"))) {
      assertEquals("AAA", file.mobs().getFirst().value("NonBExtEnum").orElseThrow().toString());
    }
    try (AafFile file = AafFile.open(Samples.converted("testVarArray"))) {
      assertEquals(
          "[\"string 1\", \"string 2\"]",
          file.mobs().getFirst().value("StringArrayProp").orElseThrow().toString());
    }
    try (AafFile file = AafFile.open(Samples.converted("testOpaque"))) {
      var opaque =
          assertInstanceOf(
              AafValue.OpaqueValue.class, file.mobs().getFirst().value("Baseline").orElseThrow());
      assertArrayEquals(new byte[] {0x7f, 0}, opaque.bytes());
    }
  }

  @Test
  void printsTheTree() throws IOException {
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    try (AafFile file = AafFile.open(Samples.generated("CutsOnly"))) {
      new AafDump(new PrintStream(bytes, true, StandardCharsets.UTF_8)).print(file);
    }
    String text = bytes.toString(StandardCharsets.UTF_8);
    assertTrue(text.startsWith("CutsOnly.aaf"));
    assertTrue(text.contains("CompositionMob"));
    assertTrue(text.contains("EditRate: "));
  }
}
