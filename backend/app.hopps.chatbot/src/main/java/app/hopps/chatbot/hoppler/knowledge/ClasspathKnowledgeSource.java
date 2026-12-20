package app.hopps.chatbot.hoppler.knowledge;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.stream.Stream;

/** Reads the knowledge folder {@code hoppler/knowledge} from the classpath, from a directory or from a jar. */
public class ClasspathKnowledgeSource implements KnowledgeSource {

    static final String FOLDER = "hoppler/knowledge";

    private final ClassLoader classLoader;

    public ClasspathKnowledgeSource() {
        this(Thread.currentThread().getContextClassLoader());
    }

    public ClasspathKnowledgeSource(ClassLoader classLoader) {
        this.classLoader = classLoader;
    }

    @Override
    public List<String> fileNames() {
        List<String> names = new ArrayList<>();
        try {
            for (URL folder : Collections.list(classLoader.getResources(FOLDER))) {
                names.addAll(list(folder));
            }
        } catch (IOException | URISyntaxException e) {
            throw new IllegalStateException("Cannot list " + FOLDER, e);
        }
        return names.stream().distinct().sorted().toList();
    }

    @Override
    public Optional<String> read(String fileName) {
        try (InputStream in = classLoader.getResourceAsStream(FOLDER + "/" + fileName)) {
            return in == null ? Optional.empty() : Optional.of(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static List<String> list(URL folder) throws IOException, URISyntaxException {
        if ("file".equals(folder.getProtocol())) {
            try (Stream<Path> files = Files.list(Path.of(folder.toURI()))) {
                return files.filter(Files::isRegularFile).map(file -> file.getFileName().toString()).toList();
            }
        }
        if ("jar".equals(folder.getProtocol())) {
            String spec = folder.getPath();
            String jarPath = spec.substring(spec.indexOf(':') + 1, spec.indexOf("!/"));
            try (JarFile jar = new JarFile(Path.of(new URL("file:" + jarPath).toURI()).toFile())) {
                List<String> names = new ArrayList<>();
                for (JarEntry entry : Collections.list(jar.entries())) {
                    String name = entry.getName();
                    if (!entry.isDirectory() && name.startsWith(FOLDER + "/")
                            && name.indexOf('/', FOLDER.length() + 1) < 0) {
                        names.add(name.substring(FOLDER.length() + 1));
                    }
                }
                return names;
            }
        }
        return List.of();
    }
}
