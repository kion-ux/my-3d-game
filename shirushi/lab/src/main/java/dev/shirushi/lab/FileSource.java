package dev.shirushi.lab;

import dev.shirushi.engine.res.ResourceSource;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/** assets/shirushi/ をディスクから直接読む。シェーダを書き換えたらすぐ反映される。 */
record FileSource(Path root) implements ResourceSource {
    @Override public InputStream open(String path) throws IOException { return Files.newInputStream(root.resolve(path)); }

    @Override public boolean exists(String path) { return Files.exists(root.resolve(path)); }
}
