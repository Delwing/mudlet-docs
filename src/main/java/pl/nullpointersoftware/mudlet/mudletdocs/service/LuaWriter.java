package pl.nullpointersoftware.mudlet.mudletdocs.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import pl.nullpointersoftware.mudlet.mudletdocs.model.LuaDescriptor;
import pl.nullpointersoftware.mudlet.mudletdocs.service.doclines.BlockState;
import pl.nullpointersoftware.mudlet.mudletdocs.service.doclines.blocktransformers.BlockTransformer;
import pl.nullpointersoftware.mudlet.mudletdocs.service.doclines.cleanup.Cleanup;
import pl.nullpointersoftware.mudlet.mudletdocs.service.doclines.plaintransformers.PlainTransformer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.ListIterator;
import java.util.Objects;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Slf4j
public class LuaWriter {

    private final Set<PlainTransformer> plainTransformers;
    private final Set<BlockTransformer> blockTransformers;
    private final Set<Cleanup> cleanups;

    public Path generateFile(String name, Set<LuaDescriptor> descriptors) {
        String dir = System.getProperty("user.dir") + "/MudletDocs/";
        try {
            Files.createDirectories(Path.of(dir));
        } catch (IOException e) {
            log.error("Cannot create directories.", e);
        }
        Path filePath = Path.of(dir + name);
        try {
            Files.writeString(filePath, "");
        } catch (IOException e) {
            log.error("Cannot prepare file {} for writing.", filePath, e);
        }
        descriptors.stream().filter(Objects::nonNull).map(this::functionGenerate).forEach(content -> {
            try {
                Files.writeString(filePath, content, StandardOpenOption.APPEND);
            } catch (IOException e) {
                log.error("Cannot write to file {}.", filePath, e);
            }
        });
        return filePath;
    }

    private String functionGenerate(LuaDescriptor descriptor) {
        ListIterator<String> docsIterator = descriptor.getDocLines().listIterator();
        BlockState blockState = new BlockState();
        while (docsIterator.hasNext()) {
            String line = docsIterator.next();
            blockState.checkForOpeners(line);
            docsIterator.set(transform(line, blockState));
            blockState.checkForClosings(line);
        }

        for (BlockTransformer blockTransformer : blockTransformers) {
            descriptor.setDocLines(blockTransformer.transformBlocks(descriptor.getDocLines()));
        }

        for (Cleanup cleanup : cleanups) {
            descriptor.setDocLines(cleanup.cleanup(descriptor.getDocLines()));
        }

        LuaSignature primary = LuaSignature.parse(Objects.requireNonNullElse(
                descriptor.getFunctionSignature(), descriptor.getFunctionName() + "()"));
        List<LuaSignature> alternatives = descriptor.getOverloads().stream()
                .map(LuaSignature::parse).distinct().toList();
        StringBuilder sb = new StringBuilder();
        appendDocumentation(sb, descriptor, primary);
        for (LuaSignature other : alternatives) {
            if (other.name().equals(primary.name()) && !other.equals(primary)) {
                sb.append(other.overload());
            }
        }
        sb.append("function ").append(primary.declaration()).append("\nend\n\n");

        // Paired headings such as "string.find, utf8.find" can omit the second argument list.
        for (LuaSignature other : alternatives) {
            if (!other.name().equals(primary.name())) {
                if (other.parameters().isEmpty()) {
                    other = new LuaSignature(other.name(), primary.parameters());
                }
                appendDocumentation(sb, descriptor, other);
                sb.append("function ").append(other.declaration()).append("\nend\n\n");
            }
        }
        return sb.toString();
    }

    private void appendDocumentation(StringBuilder sb, LuaDescriptor descriptor, LuaSignature signature) {
        descriptor.getDocLines().forEach(line -> sb.append("--- ").append(line).append("\n"));
        for (var parameter : signature.parameters()) {
            if (parameter.optional()) {
                sb.append("---@param ").append(parameter.annotation()).append(" any\n");
            }
        }
    }

    public String transform(String line, BlockState blockState) {
        for (PlainTransformer plainTransformer : plainTransformers) {
            line = plainTransformer.transform(line, blockState);
        }
        return line;
    }
}
