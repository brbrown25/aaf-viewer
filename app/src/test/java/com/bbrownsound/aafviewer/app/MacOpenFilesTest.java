package com.bbrownsound.aafviewer.app;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.net.URI;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class MacOpenFilesTest {

  @BeforeAll
  static void startToolkit() throws Exception {
    Fx.start();
  }

  @Test
  void keepsAnEarlyFileUntilTheWindowIsReady() throws Exception {
    URI early = Path.of("an early file.aaf").toUri();
    URI late = Path.of("LATE.AAF").toUri();
    MacOpenFiles.received(List.of(URI.create("https://example.com/x.aaf"), early));

    BlockingQueue<Path> opened = new LinkedBlockingQueue<>();
    MacOpenFiles.openWith(opened::add);
    assertEquals(Path.of(early), opened.poll(5, TimeUnit.SECONDS));

    MacOpenFiles.received(List.of(Path.of("notes.txt").toUri(), late));
    assertEquals(Path.of(late), opened.poll(5, TimeUnit.SECONDS));
  }
}
