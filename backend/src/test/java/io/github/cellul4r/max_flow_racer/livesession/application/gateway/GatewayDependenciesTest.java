package io.github.cellul4r.max_flow_racer.livesession.application.gateway;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * Keeps the dependencies one-way: the gateways may use the domain and the
 * error vocabulary, never the use cases, so the use-case package and the
 * gateway package can't depend on each other.
 */
class GatewayDependenciesTest {
    private static final Path GATEWAYS =
            Path.of("src/main/java/io/github/cellul4r/max_flow_racer/livesession/application/gateway");
    private static final String APPLICATION = "import io.github.cellul4r.max_flow_racer.livesession.application.";

    @Test
    void gatewaysNeverImportTheUseCasePackage() throws IOException {
        List<String> offending;
        try (Stream<Path> files = Files.list(GATEWAYS)) {
            List<Path> sources = files.filter(file -> file.toString().endsWith(".java")).toList();
            assertFalse(sources.isEmpty(), "No gateway sources found under " + GATEWAYS.toAbsolutePath());
            offending = sources.stream()
                    .flatMap(GatewayDependenciesTest::importLines)
                    .filter(line -> line.startsWith(APPLICATION))
                    .filter(line -> !line.startsWith(APPLICATION + "error.")
                            && !line.startsWith(APPLICATION + "gateway."))
                    .toList();
        }

        assertEquals(List.of(), offending);
    }

    private static Stream<String> importLines(Path file) {
        try {
            return Files.readAllLines(file).stream().map(String::strip).filter(line -> line.startsWith("import "));
        } catch (IOException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
