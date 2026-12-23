/*
 * Copyright 2026 Jeroen Gremmen
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package de.sayayi.lib.antlr4;

import de.sayayi.lib.antlr4.AbstractAntlr4Parser.WalkerSupplier;
import de.sayayi.lib.antlr4.syntax.GenericSyntaxErrorFormatter;
import de.sayayi.lib.antlr4.syntax.SyntaxErrorException;
import de.sayayi.lib.antlr4.walker.Walker;
import org.antlr.v4.runtime.*;
import org.antlr.v4.runtime.misc.Pair;
import org.antlr.v4.runtime.tree.TerminalNode;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

import static de.sayayi.lib.antlr4.walker.Walker.WALK_ENTER_RULES_HEAP;
import static de.sayayi.lib.antlr4.walker.Walker.WALK_FULL_HEAP;
import static org.antlr.v4.runtime.CharStreams.fromString;
import static org.antlr.v4.runtime.Token.EOF;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.params.provider.Arguments.arguments;


/**
 * @author Jeroen Gremmen
 * @since 0.7.1
 */
@DisplayName("Abstract ANTLR4 parser")
class AbstractAntlr4ParserTest
{
  private final JsonTestCompiler compiler = new JsonTestCompiler();


  static Stream<Arguments> consoleErrorListenerCases()
  {
    final var formatter = new GenericSyntaxErrorFormatter(8, 0, 0, 0);

    return Stream.of(
        arguments("default constructor", new AbstractAntlr4Parser() {}, false),
        arguments("formatter only", new AbstractAntlr4Parser(formatter) {}, false),
        arguments("keep console error listeners", new AbstractAntlr4Parser(formatter, true) {}, true),
        arguments("remove console error listeners", new AbstractAntlr4Parser(formatter, false) {}, false));
  }


  @ParameterizedTest(name = "{0}")
  @MethodSource("consoleErrorListenerCases")
  @DisplayName("parse() removes ANTLR's console error listeners from lexer and parser unless they are to be kept")
  void consoleErrorListeners(String description, AbstractAntlr4Parser antlr4Parser, boolean expectConsoleListener)
  {
    final var lexer = new JSONLexer(fromString("[1]"));
    final var parser = new AtomicReference<JSONParser>();

    antlr4Parser.parse(lexer, l -> {
      parser.set(new JSONParser(new CommonTokenStream(l)));
      return parser.get();
    }, JSONParser::json);

    assertAll(
        () -> assertEquals(expectConsoleListener, lexer.getErrorListeners().contains(ConsoleErrorListener.INSTANCE)),
        () -> assertEquals(expectConsoleListener,
            parser.get().getErrorListeners().contains(ConsoleErrorListener.INSTANCE)));
  }


  @Test
  @DisplayName("The constructor rejects a null syntax error formatter")
  @SuppressWarnings("DataFlowIssue")
  void nullSyntaxErrorFormatter()
  {
    final var exception = assertThrows(NullPointerException.class, () -> new AbstractAntlr4Parser(null) {});

    assertEquals("syntaxErrorFormatter must not be null", exception.getMessage());
  }


  @Test
  @DisplayName("syntaxError() rejects a null error message")
  @SuppressWarnings("DataFlowIssue")
  void nullErrorMessage()
  {
    final var exception = assertThrows(NullPointerException.class, () -> new AbstractAntlr4Parser() {
      { syntaxError(null); }
    });

    assertEquals("errorMessage must not be null", exception.getMessage());
  }


  @Test
  @DisplayName("A syntax error without a cause is reported with a null cause")
  void reportWithoutCause()
  {
    final var token = new CommonToken(new Pair<>(null, fromString("[1]")), 0, 0, 0, 0);
    token.setLine(1);

    final var exception = assertThrows(SyntaxErrorException.class, () -> new AbstractAntlr4Parser() {
      { syntaxError("failed").with(token).withCause(null).report(); }
    });

    assertAll(
        () -> assertEquals("failed", exception.getErrorMessage()),
        () -> assertNull(exception.getCause()));
  }


  static Stream<Arguments> tokenRecognitionCases()
  {
    return Stream.of(
        arguments("[x]", "x", false),
        arguments("[1, x", "x", false),
        arguments("\"abc", "\"abc", true),
        arguments("[\"abc", "\"abc", true));
  }


  @ParameterizedTest(name = "{0}")
  @MethodSource("tokenRecognitionCases")
  @DisplayName("createTokenRecognitionMessage() gets the failing text and whether the input ended inside the token")
  void tokenRecognitionMessageArguments(String input, String expectedText, boolean expectedEOF)
  {
    final var recordedText = new AtomicReference<String>();
    final var recordedEOF = new AtomicReference<Boolean>();
    final var antlr4Parser = new AbstractAntlr4Parser() {
      @Override
      protected @NotNull String createTokenRecognitionMessage(@NotNull Lexer lexer, @NotNull String text,
                                                              boolean hasEOF)
      {
        recordedText.set(text);
        recordedEOF.set(hasEOF);

        return super.createTokenRecognitionMessage(lexer, text, hasEOF);
      }
    };

    assertThrows(SyntaxErrorException.class, () -> antlr4Parser.parse(new JSONLexer(fromString(input)),
        l -> new JSONParser(new CommonTokenStream(l)), JSONParser::json));
    assertAll(
        () -> assertEquals(expectedText, recordedText.get()),
        () -> assertEquals(expectedEOF, recordedEOF.get()));
  }


  static Stream<Arguments> quotedDisplayTextCases()
  {
    return Stream.of(
        arguments("abc", "'abc'"),
        arguments("", "''"),
        arguments("it's", "\"it's\""),
        arguments("'\"", "´'\"´"),
        arguments("a\nb\rc\td", "'a\\nb\\rc\\td'"));
  }


  @ParameterizedTest(name = "[{index}] {1}")
  @MethodSource("quotedDisplayTextCases")
  @DisplayName("getQuotedDisplayText() escapes line breaks and tabs and quotes with a character not in the text")
  void quotedDisplayText(String text, String expected) {
    assertEquals(expected, compiler.getQuotedDisplayText(text));
  }


  static Stream<Arguments> tokenDisplayTextCases()
  {
    return Stream.of(
        arguments("no token", null, "<no token>"),
        arguments("token with text", new CommonToken(1, "abc"), "'abc'"),
        arguments("token without text", new CommonToken(5), "<5>"),
        arguments("EOF token", new CommonToken(EOF, "<EOF>"), "<EOF>"));
  }


  @ParameterizedTest(name = "{0}")
  @MethodSource("tokenDisplayTextCases")
  @DisplayName("getTokenDisplayText() quotes the token text and shows placeholders for missing text")
  void tokenDisplayText(String description, Token token, String expected)
  {
    final var parser = new JSONParser(new CommonTokenStream(new JSONLexer(fromString(""))));

    assertEquals(expected, compiler.getTokenDisplayText(parser, token));
  }


  static Stream<Arguments> eofTokenCases()
  {
    return Stream.of(
        arguments("no token", null, false),
        arguments("EOF token", new CommonToken(EOF), true),
        arguments("other token", new CommonToken(1, "x"), false));
  }


  @ParameterizedTest(name = "{0}")
  @MethodSource("eofTokenCases")
  @DisplayName("isEOFToken() is true for tokens of type EOF only")
  void eofToken(String description, Token token, boolean expected) {
    assertEquals(expected, compiler.isEOFToken(token));
  }


  @Test
  @DisplayName("getTerminalToken() returns the token of a terminal child and null for a rule child")
  void terminalToken()
  {
    final var json = compiler.parseJson("[1]");

    assertAll(
        () -> assertNull(compiler.getTerminalToken(json, 0)),
        () -> assertEquals(EOF, requireToken(compiler.getTerminalToken(json, 1)).getType()));
  }


  @Test
  @DisplayName("walk() uses the walker provided by a WalkerSupplier listener")
  void walkWithWalkerSupplier()
  {
    final var listener = new RecordingListener(WALK_ENTER_RULES_HEAP);
    compiler.walk(listener, compiler.parseJson("[1]"));

    assertEquals(List.of("enter json", "enter value", "enter arr", "enter value"), listener.events);
  }


  @Test
  @DisplayName("walk() uses WALK_FULL_HEAP for a WalkerSupplier listener not overriding getWalker()")
  void walkWithDefaultWalkerSupplier()
  {
    final var listener = new RecordingListener(null);
    compiler.walk(listener, compiler.parseJson("[1]"));

    assertEquals(WALK_FULL_HEAP, listener.getWalker());
    assertEquals(List.of(
        "enterEveryRule", "enter json", "enterEveryRule", "enter value", "enterEveryRule", "enter arr",
        "terminal [", "enterEveryRule", "enter value", "terminal 1", "exit value", "exitEveryRule", "terminal ]",
        "exit arr", "exitEveryRule", "exit value", "exitEveryRule", "terminal <EOF>", "exit json", "exitEveryRule"),
        listener.events);
  }


  private static @NotNull Token requireToken(Token token)
  {
    assertNotNull(token);
    return token;
  }




  private static final class RecordingListener extends JSONBaseListener implements WalkerSupplier
  {
    private final Walker walker;
    private final List<String> events = new ArrayList<>();


    private RecordingListener(Walker walker) {
      this.walker = walker;
    }


    @Override
    public @NotNull Walker getWalker() {
      return walker == null ? WalkerSupplier.super.getWalker() : walker;
    }


    @Override public void enterEveryRule(ParserRuleContext ctx) { events.add("enterEveryRule"); }
    @Override public void exitEveryRule(ParserRuleContext ctx) { events.add("exitEveryRule"); }
    @Override public void visitTerminal(TerminalNode node) { events.add("terminal " + node.getText()); }

    @Override public void enterJson(JSONParser.JsonContext ctx) { events.add("enter json"); }
    @Override public void exitJson(JSONParser.JsonContext ctx) { events.add("exit json"); }
    @Override public void enterArr(JSONParser.ArrContext ctx) { events.add("enter arr"); }
    @Override public void exitArr(JSONParser.ArrContext ctx) { events.add("exit arr"); }
    @Override public void enterValue(JSONParser.ValueContext ctx) { events.add("enter value"); }
    @Override public void exitValue(JSONParser.ValueContext ctx) { events.add("exit value"); }
  }
}
