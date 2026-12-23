package de.sayayi.lib.antlr4;

import de.sayayi.lib.antlr4.syntax.GenericSyntaxErrorFormatter;
import lombok.val;
import org.antlr.v4.runtime.CharStream;
import org.antlr.v4.runtime.CommonToken;
import org.antlr.v4.runtime.CommonTokenFactory;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.UnbufferedCharStream;
import org.antlr.v4.runtime.misc.Pair;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;
import java.io.StringReader;
import java.util.stream.Stream;

import static java.util.Objects.requireNonNull;
import static org.antlr.v4.runtime.CharStreams.fromStream;
import static org.antlr.v4.runtime.CharStreams.fromString;
import static org.antlr.v4.runtime.Token.DEFAULT_CHANNEL;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.junit.jupiter.api.TestInstance.Lifecycle.PER_CLASS;


@TestInstance(PER_CLASS)
@DisplayName("Generic syntax error formatting")
@SuppressWarnings("SpellCheckingInspection")
class GenericSyntaxErrorFormatterTest
{
  private CharStream inputStream;


  @BeforeAll
  void init() throws IOException
  {
    inputStream = fromStream(requireNonNull(
        getClass().getResourceAsStream("/de/sayayi/lib/antlr4/lorem-ipsum.txt")));
  }


  @Test
  @DisplayName("Format a single error line without context")
  void format1LineNoContext()
  {
    val formatter = new GenericSyntaxErrorFormatter(8, 0, 0, 1);
    val msg = formatter.format(
        createTokenWithLocation(99, 104, 2, 3),
        createTokenWithLocation(122, 129, 2, 26), null);

    assertEquals("""
        \
         2: ut labore et dolore magna aliquyam erat, sed diam voluptua. At vero eos et accusam et justo duo
               ^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^
        """, msg);
  }


  @Test
  @DisplayName("Format a single error line with context")
  void format1LineWithContext()
  {
    val formatter = new GenericSyntaxErrorFormatter(8, 2, 1, 2);
    val msg = formatter.format(
        createTokenWithLocation(99, 104, 2, 3),
        createTokenWithLocation(122, 129, 2, 26), null);

    assertEquals("""
        \
          1: Lorem ipsum dolor sit amet, consetetur sadipscing elitr, sed diam nonumy eirmod tempor invidunt
          2: ut labore et dolore magna aliquyam erat, sed diam voluptua. At vero eos et accusam et justo duo
                ^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^
          3: dolores et ea rebum. Stet clita kasd gubergren, no sea takimata sanctus est Lorem ipsum dolor
        """, msg);
  }


  @Test
  @DisplayName("Format a single error line with context and prefix")
  void format1LineWithContextAndPrefix()
  {
    val formatter = new GenericSyntaxErrorFormatter(8, 2, 1, "> ");
    val msg = formatter.format(
        createTokenWithLocation(99, 104, 2, 3),
        createTokenWithLocation(122, 129, 2, 26), null);

    assertEquals("""
        \
        > 1: Lorem ipsum dolor sit amet, consetetur sadipscing elitr, sed diam nonumy eirmod tempor invidunt
        > 2: ut labore et dolore magna aliquyam erat, sed diam voluptua. At vero eos et accusam et justo duo
        >       ^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^
        > 3: dolores et ea rebum. Stet clita kasd gubergren, no sea takimata sanctus est Lorem ipsum dolor
        """, msg);
  }


  @Test
  @DisplayName("Format 3 error lines with context")
  void format3LineWithContext()
  {
    val formatter = new GenericSyntaxErrorFormatter(8, 1, 1, " ");
    val msg = formatter.format(
        createTokenWithLocation(586, 589, 7, 16),
        createTokenWithLocation(615, 618, 9, 22), null);

    assertEquals("""
        \
         06: justo duo dolores et ea rebum. Stet clita kasd gubergren, no sea takimata sanctus est Lorem
         07: ipsum dolor sit amet.
                             ^^^^^
         08:\s
         09: Lorem ipsum dolor sit amet, consetetur sadipscing elitr, sed diam nonumy eirmod tempor invidunt
             ^^^^^^^^^^^^^^^^^^^^^^^^^^
         10: ut labore et dolore magna aliquyam erat, sed diam voluptua. At vero eos et accusam et justo duo
        """, msg);
  }


  Stream<Arguments> invalidTokenCases()
  {
    final var tokenWithStream = createTokenWithLocation(99, 104, 2, 3);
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
        arguments("null prefix", (Executable)() -> new GenericSyntaxErrorFormatter(8, 0, 0, (String)null),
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
    final var startToken = createTokenWithLocation(586, 589, 7, 16);
    final var stopToken = createTokenWithLocation(615, 618, 9, 22);
    final var allLines = new GenericSyntaxErrorFormatter(8, 100, 100, 1).format(startToken, stopToken, null);

    assertAll(
        () -> assertTrue(allLines.startsWith(" 01: ")),
        () -> assertTrue(allLines.contains("\n 14: ")),
        () -> assertEquals(allLines, new GenericSyntaxErrorFormatter(8, Integer.MAX_VALUE, Integer.MAX_VALUE, 1)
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
        arguments(10, ' ', null, null, Integer.MAX_VALUE, "2147483647"),
        arguments(0, '0', "> ", null, 1234, "> "),
        arguments(0, '0', "> ", null, 3, "> "));
  }


  @ParameterizedTest(name = "[{index}] \"{5}\"")
  @MethodSource("lineNumberFormatCases")
  @DisplayName("DefaultLineNumberFormatter pads the line number to its width and adds prefix and suffix")
  void defaultLineNumberFormatter(int width, char paddingChar, String prefix, String suffix, int lineNumber,
                                  String expected)
  {
    final var lineNumberFormatter =
        new GenericSyntaxErrorFormatter.DefaultLineNumberFormatter(width, paddingChar, prefix, suffix);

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
        () -> new GenericSyntaxErrorFormatter.DefaultLineNumberFormatter(width, '0', null, ": "));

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
    final var lineNumberFormatter =
        new GenericSyntaxErrorFormatter.DefaultLineNumberFormatter(width, '0', null, ": ");
    final var exception =
        assertThrows(IllegalArgumentException.class, () -> lineNumberFormatter.format(lineNumber, false));

    assertEquals(expectedMessage, exception.getMessage());
  }


  @Test
  @DisplayName("Subclasses in other packages can create locations at arbitrary positions")
  void customLocations()
  {
    val formatter = new GenericSyntaxErrorFormatter(8, 0, 0, 1) {
      @Override
      protected @NotNull Location getStartLocation(@NotNull Token startToken)
      {
        final var location = new Location(startToken);
        return new Location(location.line(), location.charPositionInLine() + 3);
      }

      @Override
      protected @NotNull Location getStopLocation(@NotNull Token stopToken) {
        return new Location(stopToken);  // first character of the stop token only
      }
    };
    val msg = formatter.format(
        createTokenWithLocation(99, 104, 2, 3),
        createTokenWithLocation(122, 129, 2, 26), null);

    assertEquals("""
        \
         2: ut labore et dolore magna aliquyam erat, sed diam voluptua. At vero eos et accusam et justo duo
                  ^^^^^^^^^^^^^^^^^^^^^
        """, msg);
  }


  @Test
  @DisplayName("Location is a value type whose ordering is consistent with equals")
  void locationValueType() {
    new LocationAssertions().verify();
  }


  @Contract(pure = true)
  private @NotNull Token createTokenWithLocation(int startIndex, int stopIndex, int line, int charPositionInLine)
  {
    return CommonTokenFactory.DEFAULT.create(new Pair<>(null, inputStream), 0, null,
        DEFAULT_CHANNEL, startIndex, stopIndex, line, charPositionInLine);
  }


  /**
   * {@code Location} is a protected nested type: it is only accessible from within a subclass.
   */
  private static final class LocationAssertions extends GenericSyntaxErrorFormatter
  {
    private LocationAssertions() {
      super(8, 0, 0, 0);
    }


    private void verify()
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
  }
}
