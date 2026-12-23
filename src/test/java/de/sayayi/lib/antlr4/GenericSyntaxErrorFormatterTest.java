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
import static org.junit.jupiter.api.Assertions.assertEquals;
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


  @Contract(pure = true)
  private @NotNull Token createTokenWithLocation(int startIndex, int stopIndex, int line, int charPositionInLine)
  {
    return CommonTokenFactory.DEFAULT.create(new Pair<>(null, inputStream), 0, null,
        DEFAULT_CHANNEL, startIndex, stopIndex, line, charPositionInLine);
  }
}
