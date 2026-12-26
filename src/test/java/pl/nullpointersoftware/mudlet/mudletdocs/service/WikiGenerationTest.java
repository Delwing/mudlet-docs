package pl.nullpointersoftware.mudlet.mudletdocs.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import pl.nullpointersoftware.mudlet.mudletdocs.service.parsers.FunctionNameParser;
import pl.nullpointersoftware.mudlet.mudletdocs.service.parsers.HeaderParser;

import java.io.IOException;
import java.nio.file.Files;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class WikiGenerationTest {
    private final PageAnalyzer analyzer = new PageAnalyzer(new HeaderParser(), new FunctionNameParser());
    private final LuaWriter writer = new LuaWriter(Set.of(), Set.of(), Set.of());

    private String generate(String wiki) throws IOException {
        return Files.readString(writer.generateFile("test.lua", analyzer.analyze(wiki)));
    }

    @Test
    void ignoresHeadingsAndSignaturesInsideExamples() throws IOException {
        String lua = generate("""
                ==mmcp.displayClientList==
                <syntaxhighlight lang="text">
                ==== ========= ====
                ==fake==
                ;fake()
                </syntaxhighlight>
                ;mmcp.displayClientList()
                === Notes ===
                More information.
                ==nextFunction==
                ;nextFunction()
                """);
        assertEquals(2, lua.lines().filter(line -> line.startsWith("function ")).count());
        assertTrue(lua.contains("--- ==== ========= ===="));
        assertTrue(lua.contains("--- More information."));
        assertTrue(lua.contains("function mmcp.displayClientList()"));
        assertTrue(lua.contains("function nextFunction()"));
    }

    @Test
    void ignoresSemicolonsInProseAndLabels() throws IOException {
        String lua = generate("==sendCmdLine==\nA command; more text\n;Parameters\n;sendCmdLine(command)");
        assertTrue(lua.contains("function sendCmdLine(command)"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"arg-1, … arg-n", "arg-1, ... arg-n", "…", "···", "..."})
    void normalizesVarargs(String args) throws IOException {
        assertTrue(generate("==raiseEvent==\n;raiseEvent(event_name, " + args + ")")
                .contains("function raiseEvent(event_name, ...)"));
    }

    @Test
    void separateNamesProduceSeparateFunctions() throws IOException {
        String lua = generate("==string.char, utf8.char==\n;string.char(...) or utf8.char(...)");
        assertTrue(lua.contains("function string.char(...)"));
        assertTrue(lua.contains("function utf8.char(...)"));
    }

    @Test
    void sameNameAlternativesProduceAnOverload() throws IOException {
        String lua = generate("==connectExitStub==\n;connectExitStub(fromID, direction) or connectExitStub(fromID, toID, [direction])");
        assertTrue(lua.contains("---@overload fun(fromID: any, toID: any, direction?: any)"));
        assertTrue(lua.contains("function connectExitStub(fromID, direction)\nend"));
    }

    @Test
    void retainsAdditionalSignaturesAndOptionalParameters() throws IOException {
        String lua = generate("==playMusicFile==\n;playMusicFile(name, [volume])\n;playMusicFile(settings)");
        assertTrue(lua.contains("---@param volume? any"));
        assertTrue(lua.contains("---@overload fun(settings: any)"));
        assertTrue(lua.contains("function playMusicFile(name, volume)"));
    }

    @Test
    void quotedCallInDocumentationIsNotAnOverload() throws IOException {
        String lua = generate("==sendSocket==\n;sendSocket(data)\n; success = sendSocket(\"data\")");
        assertFalse(lua.contains("---@overload"));
        assertTrue(lua.contains("sendSocket(\"data\")"));
    }

    @Test
    void preservesPairedShorthandAndNestedOptionalParameters() throws IOException {
        String lua = generate("==string.find, utf8.find==\n;string.find(text, pattern [, init [, plain]]) or utf8.find");
        assertTrue(lua.contains("function string.find(text, pattern, init, plain)"));
        assertTrue(lua.contains("function utf8.find(text, pattern, init, plain)"));
        assertEquals(2, lua.lines().filter("---@param init? any"::equals).count());
        assertEquals(2, lua.lines().filter("---@param plain? any"::equals).count());
        assertFalse(lua.contains("---@param pattern?"));
    }

    @Test
    void preservesNowikiMethodsAndDefaultValues() throws IOException {
        String lua = generate("==db:add==\n;<nowiki>db:add(sheet, ...)</nowiki>\n==feedTriggers==\n;feedTriggers(text[, dataIsUtf8Encoded = true])");
        assertTrue(lua.contains("function db:add(sheet, ...)"));
        assertTrue(lua.contains("---@param dataIsUtf8Encoded? any"));
        assertTrue(lua.contains("function feedTriggers(text, dataIsUtf8Encoded)"));
    }

    @Test
    void handlesDocumentedVarargRanges() throws IOException {
        String lua = generate("==db:AND==\n;db:AND(sub-expression1, …, sub-expressionN)\n==sendMSDP==\n;sendMSDP(variable[, value][, value...])");
        assertTrue(lua.contains("function db:AND(...)"));
        assertTrue(lua.contains("function sendMSDP(variable, ...)"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"bar(a) or see [[#foo]]", "bar(a) or other(a)", "bar(a, 1)", "bar(a, true)"})
    void keepsInvalidAlternativesAsDocumentation(String example) throws IOException {
        String lua = generate("==bar==\n;bar(a)\n;" + example);
        assertTrue(lua.contains("--- ;" + example));
        assertFalse(lua.contains("---@overload"));
        assertEquals(1, lua.lines().filter(line -> line.startsWith("function ")).count());
    }

    @ParameterizedTest
    @ValueSource(strings = {"<pre/>", "<pre>example</pre >", "<SOURCE />", "<syntaxhighlight lang=\"text\">\n==fake==\n</syntaxhighlight >"})
    void resumesParsingAfterCodeTags(String example) throws IOException {
        String lua = generate("==first==\n;first()\n" + example + "\n==second==\n;second(a)");
        assertTrue(lua.contains("function second(a)"));
        assertFalse(lua.contains("function fake"));
    }

    @Test
    void acceptsTrailingCommentsOnHeadings() throws IOException {
        String lua = generate("==foo== <!-- available in 4.0 -->\n;foo(a)\n=== Notes === <!-- details -->");
        assertTrue(lua.contains("function foo(a)"));
        assertFalse(lua.contains("function Notes"));
    }
}
