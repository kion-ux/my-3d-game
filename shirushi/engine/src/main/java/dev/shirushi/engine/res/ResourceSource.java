package dev.shirushi.engine.res;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** assets/shirushi/ 以下を読む窓口。Minecraft内ではResourceManager、labではファイルを読む。 */
public interface ResourceSource {
    InputStream open(String path) throws IOException;

    boolean exists(String path);

    default String text(String path) {
        try (InputStream in = open(path)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("リソースが読めません: " + path, e);
        }
    }

    default byte[] bytes(String path) {
        try (InputStream in = open(path)) {
            return in.readAllBytes();
        } catch (IOException e) {
            throw new IllegalStateException("リソースが読めません: " + path, e);
        }
    }
}
