package com.bookworm.contract;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.parser.OpenAPIV3Parser;
import io.swagger.v3.parser.core.models.ParseOptions;
import io.swagger.v3.parser.core.models.SwaggerParseResult;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Comparator;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * Lists the operations a contract documents and the handlers an application registers, and
 * compares the two in both directions (FR-009).
 */
final class ContractDrift {

    private static final String API_PREFIX = "/api/";
    private static final Pattern PATH_VARIABLE = Pattern.compile("\\{[^/}]+}");

    private ContractDrift() {
    }

    /** One method and path; path variables are compared by position, not by name. */
    record Endpoint(String method, String path) implements Comparable<Endpoint> {

        private static final Comparator<Endpoint> ORDER =
                Comparator.comparing(Endpoint::path).thenComparing(Endpoint::method);

        Endpoint {
            method = method.toUpperCase(Locale.ROOT);
            path = PATH_VARIABLE.matcher(path).replaceAll("{}");
        }

        @Override
        public int compareTo(Endpoint other) {
            return ORDER.compare(this, other);
        }

        @Override
        public String toString() {
            return method + " " + path;
        }
    }

    record Report(Set<Endpoint> documentedButNotImplemented, Set<Endpoint> implementedButNotDocumented) {

        boolean isEmpty() {
            return documentedButNotImplemented.isEmpty() && implementedButNotDocumented.isEmpty();
        }

        /** One line per difference; empty when there is none, so it reads well as an assertion message. */
        String describe() {
            return java.util.stream.Stream.concat(
                            documentedButNotImplemented.stream().map(e -> "documented but not implemented: " + e),
                            implementedButNotDocumented.stream().map(e -> "implemented but not documented: " + e))
                    .collect(Collectors.joining("\n"));
        }
    }

    static Set<Endpoint> documented(Path contract) {
        Set<Endpoint> found = new TreeSet<>();
        read(contract).getPaths().forEach((path, item) ->
                item.readOperationsMap().keySet().forEach(method -> found.add(new Endpoint(method.name(), path))));
        return found;
    }

    /**
     * Operations with no security requirement or an explicit anonymous alternative are reachable without
     * credentials. An absent entry is not public: the contract check rejects it, and deny by default applies.
     */
    static Set<Endpoint> publicOperations(Path contract) {
        Set<Endpoint> found = new TreeSet<>();
        read(contract).getPaths().forEach((path, item) ->
                item.readOperationsMap().forEach((method, operation) -> {
                    if (operation.getSecurity() != null
                            && (operation.getSecurity().isEmpty()
                                    || operation.getSecurity().stream().anyMatch(SecurityRequirement::isEmpty))) {
                        found.add(new Endpoint(method.name(), path));
                    }
                }));
        return found;
    }

    private static OpenAPI read(Path contract) {
        ParseOptions options = new ParseOptions();
        options.setResolve(true);
        // A file URI keeps the path valid when it contains spaces.
        SwaggerParseResult result = new OpenAPIV3Parser().readLocation(contract.toUri().toString(), null, options);
        if (result.getOpenAPI() == null || result.getOpenAPI().getPaths() == null) {
            throw new IllegalStateException("The contract could not be read: " + result.getMessages());
        }
        return result.getOpenAPI();
    }

    static Set<Endpoint> implemented(RequestMappingHandlerMapping mapping) {
        return implemented(mapping.getHandlerMethods().keySet());
    }

    /** Only the API area is compared; a mapping that accepts every method is listed as {@code ANY}. */
    static Set<Endpoint> implemented(Collection<RequestMappingInfo> mappings) {
        Set<Endpoint> found = new TreeSet<>();
        for (RequestMappingInfo info : mappings) {
            Set<String> methods = info.getMethodsCondition().getMethods().stream()
                    .map(RequestMethod::name)
                    .collect(Collectors.toCollection(TreeSet::new));
            if (methods.isEmpty()) {
                methods = Set.of("ANY");
            }
            for (String pattern : info.getPatternValues()) {
                if (pattern.startsWith(API_PREFIX)) {
                    for (String method : methods) {
                        found.add(new Endpoint(method, pattern));
                    }
                }
            }
        }
        return found;
    }

    static Report compare(Set<Endpoint> documented, Set<Endpoint> implemented) {
        Set<Endpoint> notImplemented = new TreeSet<>(documented);
        notImplemented.removeAll(implemented);
        Set<Endpoint> notDocumented = new TreeSet<>(implemented);
        notDocumented.removeAll(documented);
        return new Report(notImplemented, notDocumented);
    }
}
