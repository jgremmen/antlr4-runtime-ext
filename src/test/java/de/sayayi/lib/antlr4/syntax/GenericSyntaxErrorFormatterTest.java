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
package de.sayayi.lib.antlr4.syntax;

import de.sayayi.lib.antlr4.syntax.GenericSyntaxErrorFormatter.DefaultLineNumberFormatter;
import de.sayayi.lib.antlr4.syntax.GenericSyntaxErrorFormatter.Location;
import org.antlr.v4.runtime.*;
import org.antlr.v4.runtime.misc.Pair;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.util.stream.Stream;

import static java.lang.Integer.MAX_VALUE;
import static java.util.Objects.requireNonNull;
import static org.antlr.v4.runtime.CharStreams.fromStream;
import static org.antlr.v4.runtime.CharStreams.fromString;
import static org.antlr.v4.runtime.Token.DEFAULT_CHANNEL;
import static org.antlr.v4.runtime.Token.EOF;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.params.provider.Arguments.arguments;


@DisplayName("Generic syntax error formatting")
class GenericSyntaxErrorFormatterTest
{
  private static final CharStream LOREM_IPSUM = loadLoremIpsum();


  static Stream<Arguments> formatCases()
  {
    final var tabbed = fromString("a\tbc");
    final var eofAfterLineBreak = CommonTokenFactory.DEFAULT.create(new Pair<>(null, fromString("ab\n")), EOF, null,
        DEFAULT_CHANNEL, 3, 2, 2, 0);
    final var supplementary = fromString("😀x");
    final var crLf = fromString("ab\r\ncd\r\nef");
    // the input is read in chunks of 8192 code points: \r ends the first chunk, \n starts the second one
    final var crLfAtChunkBoundary = fromString("x".repeat(8191) + "\r\nab");
    final var manyChunks = fromString("line\n".repeat(5000) + "error");

    return Stream.of(
        arguments("Without context lines only the error line is shown, with the token range marked",
            new GenericSyntaxErrorFormatter(8, 0, 0, 1),
            token(LOREM_IPSUM, 99, 104, 2, 3), token(LOREM_IPSUM, 122, 129, 2, 26), """
            \
             2: ut labore et dolore magna aliquyam erat, sed diam voluptua. At vero eos et accusam et justo duo
                   ^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^
            """),
        arguments("Context lines are shown before and after the error line, limited by the start of the input",
            new GenericSyntaxErrorFormatter(8, 2, 1, 2),
            token(LOREM_IPSUM, 99, 104, 2, 3), token(LOREM_IPSUM, 122, 129, 2, 26), """
            \
              1: Lorem ipsum dolor sit amet, consetetur sadipscing elitr, sed diam nonumy eirmod tempor invidunt
              2: ut labore et dolore magna aliquyam erat, sed diam voluptua. At vero eos et accusam et justo duo
                    ^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^
              3: dolores et ea rebum. Stet clita kasd gubergren, no sea takimata sanctus est Lorem ipsum dolor
            """),
        arguments("Every output line starts with the given prefix",
            new GenericSyntaxErrorFormatter(8, 2, 1, "> "),
            token(LOREM_IPSUM, 99, 104, 2, 3), token(LOREM_IPSUM, 122, 129, 2, 26), """
            > 1: Lorem ipsum dolor sit amet, consetetur sadipscing elitr, sed diam nonumy eirmod tempor invidunt
            > 2: ut labore et dolore magna aliquyam erat, sed diam voluptua. At vero eos et accusam et justo duo
            >       ^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^
            > 3: dolores et ea rebum. Stet clita kasd gubergren, no sea takimata sanctus est Lorem ipsum dolor
            """),
        arguments("An error range spanning 3 lines is marked on each of its non-empty lines",
            new GenericSyntaxErrorFormatter(8, 1, 1, " "),
            token(LOREM_IPSUM, 586, 589, 7, 16), token(LOREM_IPSUM, 615, 618, 9, 22), """
            \
             06: justo duo dolores et ea rebum. Stet clita kasd gubergren, no sea takimata sanctus est Lorem
             07: ipsum dolor sit amet.
                                 ^^^^^
             08:\s
             09: Lorem ipsum dolor sit amet, consetetur sadipscing elitr, sed diam nonumy eirmod tempor invidunt
                 ^^^^^^^^^^^^^^^^^^^^^^^^^^
             10: ut labore et dolore magna aliquyam erat, sed diam voluptua. At vero eos et accusam et justo duo
            """),
        arguments("Tabs are expanded to the tab size and the marker is placed after the expanded tab",
            new GenericSyntaxErrorFormatter(4, 0, 0, 0),
            token(tabbed, 2, 2, 1, 2), token(tabbed, 3, 3, 1, 3), """
            a   bc
                ^^
            """),
        arguments("An EOF token after a trailing line break marks the empty last line",
            new GenericSyntaxErrorFormatter(8, 1, 0, 0),
            eofAfterLineBreak, eofAfterLineBreak, """
            1: ab
            2:\s
               ^
            """),
        arguments("A supplementary character occupies a single marker column",
            new GenericSyntaxErrorFormatter(8, 0, 0, 0),
            token(supplementary, 1, 1, 1, 1), token(supplementary, 1, 1, 1, 1), """
            😀x
             ^
            """),
        arguments("CRLF line breaks separate lines like LF line breaks",
            new GenericSyntaxErrorFormatter(8, 1, 1, 0),
            token(crLf, 4, 5, 2, 0), token(crLf, 4, 5, 2, 0), """
            1: ab
            2: cd
               ^^
            3: ef
            """),
        arguments("A CRLF line break split across two input chunks is a single line break",
            new GenericSyntaxErrorFormatter(8, 1, 0, 0),
            token(crLfAtChunkBoundary, 8193, 8194, 2, 0), token(crLfAtChunkBoundary, 8193, 8194, 2, 0),
            "1: " + "x".repeat(8191) + """

            2: ab
               ^^
            """),
        arguments("An error several input chunks into the input shows the right lines and line numbers",
            new GenericSyntaxErrorFormatter(8, 1, 0, 0),
            token(manyChunks, 25000, 25004, 5001, 0), token(manyChunks, 25000, 25004, 5001, 0), """
            5000: line
            5001: error
                  ^^^^^
            """));
  }


  @ParameterizedTest(name = "{0}")
  @MethodSource("formatCases")
  @DisplayName("format() shows the error lines with line numbers and context and marks the error range")
  void format(String description, GenericSyntaxErrorFormatter formatter, Token startToken, Token stopToken,
              String expected) {
    assertEquals(expected, formatter.format(startToken, stopToken, null));
  }


  static Stream<Arguments> invalidTokenCases()
  {
    final var tokenWithStream = token(LOREM_IPSUM, 99, 104, 2, 3);
    final var tokenWithoutStream = new CommonToken(0, "test");
    final var tokenFromOtherStream = CommonTokenFactory.DEFAULT
        .create(new Pair<>(null, fromString("test")), 0, null, DEFAULT_CHANNEL, 0, 3, 1, 0);
    final var tokenFromUnbufferedStream = CommonTokenFactory.DEFAULT
        .create(new Pair<>(null, new UnbufferedCharStream(new StringReader("test"))), 0, null, DEFAULT_CHANNEL,
            0, 3, 1, 0);

    return Stream.of(
        arguments("start token without input stream", tokenWithoutStream, tokenWithStream,
            "start token [@-1,0:0='test',<0>,0:-1] has no input stream"),
        arguments("stop token without input stream", tokenWithStream, tokenWithoutStream,
            "stop token [@-1,0:0='test',<0>,0:-1] has no input stream"),
        arguments("tokens from different input streams", tokenWithStream, tokenFromOtherStream,
            "originate from different input streams"),
        arguments("unbuffered input stream", tokenFromUnbufferedStream, tokenFromUnbufferedStream,
            "input stream org.antlr.v4.runtime.UnbufferedCharStream (source <unknown>) does not provide access " +
            "to the complete input"));
  }


  @ParameterizedTest(name = "{0}")
  @MethodSource("invalidTokenCases")
  @DisplayName("format() rejects tokens without a common, fully accessible input stream with IllegalArgumentException")
  void formatInvalidTokens(String description, Token startToken, Token stopToken, String expectedMessagePart)
  {
    final var formatter = new GenericSyntaxErrorFormatter(8, 0, 0, 0);
    final var exception = assertThrows(IllegalArgumentException.class,
        () -> formatter.format(startToken, stopToken, null));

    assertTrue(exception.getMessage().contains(expectedMessagePart),
        () -> "unexpected message: " + exception.getMessage());
  }


  @SuppressWarnings("DataFlowIssue")
  static Stream<Arguments> invalidConfigurationCases()
  {
    return Stream.of(
        arguments("tab size 0", (Executable)() -> new GenericSyntaxErrorFormatter(0, 0, 0, 0),
            IllegalArgumentException.class, "tabSize must be at least 1"),
        arguments("negative lines before", (Executable)() -> new GenericSyntaxErrorFormatter(8, -1, 0, 0),
            IllegalArgumentException.class, "showLinesBefore must be at least 0"),
        arguments("negative lines after", (Executable)() -> new GenericSyntaxErrorFormatter(8, 0, -1, " "),
            IllegalArgumentException.class, "showLinesAfter must be at least 0"),
        arguments("negative indent", (Executable)() -> new GenericSyntaxErrorFormatter(8, 0, 0, -1),
            IllegalArgumentException.class, "indent must be at least 0"),
        arguments("null prefix", (Executable)() -> new GenericSyntaxErrorFormatter(8, 0, 0, null),
            NullPointerException.class, "prefix must not be null"));
  }


  @ParameterizedTest(name = "{0}")
  @MethodSource("invalidConfigurationCases")
  @DisplayName("Constructor rejects an invalid configuration with a descriptive exception")
  void invalidConfiguration(String description, Executable constructor, Class<? extends Exception> expectedType,
                            String expectedMessage) {
    assertEquals(expectedMessage, assertThrows(expectedType, constructor).getMessage());
  }


  @Test
  @DisplayName("Context line counts beyond the input show all lines, even Integer.MAX_VALUE")
  void maxContextLines()
  {
    final var startToken = token(LOREM_IPSUM, 586, 589, 7, 16);
    final var stopToken = token(LOREM_IPSUM, 615, 618, 9, 22);
    final var allLines = new GenericSyntaxErrorFormatter(8, 100, 100, 1).format(startToken, stopToken, null);

    assertAll(
        () -> assertTrue(allLines.startsWith(" 01: ")),
        () -> assertTrue(allLines.contains("\n 14: ")),
        () -> assertEquals(allLines, new GenericSyntaxErrorFormatter(8, MAX_VALUE, MAX_VALUE, 1)
            .format(startToken, stopToken, null)));
  }


  static Stream<Arguments> lineNumberFormatCases()
  {
    return Stream.of(
        arguments(3, '0', null, ": ", 7, "007: "),
        arguments(3, '0', null, ": ", 100, "100: "),
        arguments(3, ' ', null, ": ", 42, " 42: "),
        arguments(2, '0', "[", "] ", 5, "[05] "),
        arguments(1, '0', null, null, 9, "9"),
        arguments(10, ' ', null, null, MAX_VALUE, "2147483647"),
        arguments(0, '0', "> ", null, 1234, "> "),
        arguments(0, '0', "> ", null, 3, "> "));
  }


  @ParameterizedTest(name = "[{index}] \"{5}\"")
  @MethodSource("lineNumberFormatCases")
  @DisplayName("DefaultLineNumberFormatter pads the line number to its width and adds prefix and suffix")
  void defaultLineNumberFormatter(int width, char paddingChar, String prefix, String suffix, int lineNumber,
                                  String expected)
  {
    final var lineNumberFormatter = new DefaultLineNumberFormatter(width, paddingChar, prefix, suffix);

    assertAll(
        () -> assertEquals(expected, lineNumberFormatter.format(lineNumber, false)),
        () -> assertEquals(expected, lineNumberFormatter.format(lineNumber, true)));
  }


  static Stream<Arguments> invalidLineNumberWidthCases()
  {
    return Stream.of(arguments(-1), arguments(11));
  }


  @ParameterizedTest(name = "width {0}")
  @MethodSource("invalidLineNumberWidthCases")
  @DisplayName("DefaultLineNumberFormatter rejects a width outside 0..10")
  void defaultLineNumberFormatterInvalidWidth(int width)
  {
    final var exception = assertThrows(IllegalArgumentException.class,
        () -> new DefaultLineNumberFormatter(width, '0', null, ": "));

    assertEquals("line number width must be in the range 0..10: " + width, exception.getMessage());
  }


  static Stream<Arguments> invalidLineNumberCases()
  {
    return Stream.of(
        arguments(2, 123, "line number 123 has more than 2 digits"),
        arguments(1, 10, "line number 10 has more than 1 digit"),
        arguments(3, 0, "line number must be positive: 0"),
        arguments(0, -5, "line number must be positive: -5"));
  }


  @ParameterizedTest(name = "[{index}] {2}")
  @MethodSource("invalidLineNumberCases")
  @DisplayName("DefaultLineNumberFormatter rejects line numbers that are not positive or do not fit its width")
  void defaultLineNumberFormatterInvalidLineNumber(int width, int lineNumber, String expectedMessage)
  {
    final var lineNumberFormatter = new DefaultLineNumberFormatter(width, '0', null, ": ");
    final var exception =
        assertThrows(IllegalArgumentException.class, () -> lineNumberFormatter.format(lineNumber, false));

    assertEquals(expectedMessage, exception.getMessage());
  }


  @Test
  @DisplayName("Location is a value type whose ordering is consistent with equals")
  void locationValueType()
  {
    final var location = new Location(2, 5);
    final var token = new CommonToken(1, "x");
    token.setLine(2);
    token.setCharPositionInLine(5);

    assertAll(
        () -> assertEquals(2, location.line()),
        () -> assertEquals(5, location.charPositionInLine()),
        () -> assertEquals(location, new Location(token)),
        () -> assertEquals(location.hashCode(), new Location(token).hashCode()),
        () -> assertEquals(0, location.compareTo(new Location(2, 5))),
        () -> assertTrue(location.compareTo(new Location(2, 6)) < 0),
        () -> assertTrue(location.compareTo(new Location(1, 9)) > 0),
        () -> assertTrue(location.compareTo(new Location(3, 0)) < 0),
        () -> assertTrue(location.isValid()),
        () -> assertFalse(new Location(0, 5).isValid()),
        () -> assertFalse(new Location(2, -1).isValid()),
        () -> assertEquals("Location(line=2,pos=6)", location.toString()),
        () -> assertEquals("Location(<invalid>)", new Location(0, 0).toString()));
  }


  @Contract(pure = true)
  private static @NotNull Token token(@NotNull CharStream inputStream, int startIndex, int stopIndex, int line,
                                      int charPositionInLine)
  {
    return CommonTokenFactory.DEFAULT.create(new Pair<>(null, inputStream), 0, null,
        DEFAULT_CHANNEL, startIndex, stopIndex, line, charPositionInLine);
  }


  private static @NotNull CharStream loadLoremIpsum()
  {
    try(final var in = requireNonNull(
        GenericSyntaxErrorFormatterTest.class.getResourceAsStream("/de/sayayi/lib/antlr4/lorem-ipsum.txt"))) {
      return fromStream(in);
    } catch(IOException ex) {
      throw new UncheckedIOException(ex);
    }
  }
}
