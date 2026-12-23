package de.sayayi.lib.antlr4;

import de.sayayi.lib.antlr4.syntax.SyntaxErrorException;
import org.antlr.v4.runtime.InputMismatchException;
import org.antlr.v4.runtime.LexerNoViableAltException;
import org.antlr.v4.runtime.NoViableAltException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;


/**
 * @author Jeroen Gremmen
 * @since 0.5.3
 */
@DisplayName("JSON parser")
class JsonParserTest
{
  private final JsonTestCompiler compiler = new JsonTestCompiler();


  @Test
  @DisplayName("JSON lexer error (single line)")
  void lexerErrorSingleLine()
  {
    var exception = assertThrows(SyntaxErrorException.class, () ->
        compiler.parseJson("{ \"test\": true, antlr:5 }"));

    assertEquals("""
          { "test": true, antlr:5 }
                          ~
        """, exception.getFormattedMessage());
    assertEquals("token recognition error at: 'a'", exception.getErrorMessage());
    assertInstanceOf(LexerNoViableAltException.class, exception.getCause());
  }


  @Test
  @DisplayName("JSON lexer error (multiple lines)")
  void lexerErrorMultipleLines()
  {
    var exception = assertThrows(SyntaxErrorException.class, () ->
        compiler.parseJson("""
        {
          "data": 4.5e-3,
          "test": ull,
          "more": true \s
        }\
        """));

    assertEquals("""
          2:   "data": 4.5e-3,
          3:   "test": ull,
                       ~
          4:   "more": true
        """, exception.getFormattedMessage());
    assertEquals("token recognition error at: 'u'", exception.getErrorMessage());
    assertInstanceOf(LexerNoViableAltException.class, exception.getCause());
  }


  @Test
  @DisplayName("JSON parser error (object size)")
  void parserErrorObjectSize()
  {
    var exception = assertThrows(SyntaxErrorException.class, () ->
        compiler.parseJson("""
        {
          "a": 1,
          "b": 2,
          "c": 3,
          "d": 4,
          "e": 5 \s
        }\
        """));

    assertEquals("""
          4:   "c": 3,
          5:   "d": 4,
               ~~~~~~~
          6:   "e": 5
               ~~~~~~
          7: }
        """, exception.getFormattedMessage());
    assertEquals("object size must be <= 3", exception.getErrorMessage());
    assertNull(exception.getCause());
  }


  @Test
  @DisplayName("Multi-line error on tab-indented input is marked like on space-indented input")
  void parserErrorObjectSizeTabIndented()
  {
    var exception = assertThrows(SyntaxErrorException.class, () ->
        compiler.parseJson("""
        {
        \t"a": 1,
        \t"b": 2,
        \t"c": 3,
        \t"d": 4,
        \t"e": 5
        }\
        """));

    assertEquals("""
          4:   "c": 3,
          5:   "d": 4,
               ~~~~~~~
          6:   "e": 5
               ~~~~~~
          7: }
        """, exception.getFormattedMessage());
    assertEquals("object size must be <= 3", exception.getErrorMessage());
  }


  @Test
  @DisplayName("Error at EOF on a line containing a tab marks the position after the expanded tab")
  void parserMismatchedInputAfterTab()
  {
    var exception = assertThrows(SyntaxErrorException.class, () ->
        compiler.parseJson("{\t\"test\""));

    assertEquals("""
          { "test"
                  ~
        """, exception.getFormattedMessage());
    assertEquals("mismatched input <EOF> expecting ':'", exception.getErrorMessage());
    assertInstanceOf(InputMismatchException.class, exception.getCause());
  }


  @Test
  @DisplayName("Error at EOF after a trailing line break marks the empty last line")
  void parserMismatchedInputAtEOFAfterLineBreak()
  {
    var exception = assertThrows(SyntaxErrorException.class, () ->
        compiler.parseJson("""
        {"test"
        """));

    assertEquals("""
          1: {"test"
          2:\s
             ~
        """, exception.getFormattedMessage());
    assertEquals("mismatched input <EOF> expecting ':'", exception.getErrorMessage());
    assertInstanceOf(InputMismatchException.class, exception.getCause());
  }


  @Test
  @DisplayName("Error on the last line of newline-terminated input shows no extra empty line")
  void parserErrorUnwantedTokenWithTrailingLineBreak()
  {
    var exception = assertThrows(SyntaxErrorException.class, () ->
        compiler.parseJson("""
        {"test":3}3
        """));

    assertEquals("""
          {"test":3}3
                    ~
        """, exception.getFormattedMessage());
    assertEquals("extraneous input '3' expecting <EOF>", exception.getErrorMessage());
  }


  @Test
  @DisplayName("Supplementary character before the error occupies a single marker column")
  void lexerErrorAfterSupplementaryCharacter()
  {
    var exception = assertThrows(SyntaxErrorException.class, () ->
        compiler.parseJson("[\"😀\", x]"));

    assertEquals("""
          ["😀", x]
                ~
        """, exception.getFormattedMessage());
    assertEquals("token recognition error at: 'x'", exception.getErrorMessage());
    assertInstanceOf(LexerNoViableAltException.class, exception.getCause());
  }


  @Test
  @DisplayName("Error range ending in a token with supplementary characters is marked up to its last character")
  void parserErrorObjectSizeWithSupplementaryCharacters()
  {
    var exception = assertThrows(SyntaxErrorException.class, () ->
        compiler.parseJson("""
        {
          "a": 1,
          "b": 2,
          "c": 3,
          "d": 4,
          "e": "😀😀"
        }\
        """));

    assertEquals("""
          4:   "c": 3,
          5:   "d": 4,
               ~~~~~~~
          6:   "e": "😀😀"
               ~~~~~~~~~
          7: }
        """, exception.getFormattedMessage());
    assertEquals("object size must be <= 3", exception.getErrorMessage());
  }


  @Test
  @DisplayName("Valid JSON is parsed and walked without error and the extracted context is returned")
  void parseValidJson()
  {
    final var json = compiler.parseJson("""
        {
          "a": [1, -2.5e3, true, false, null],
          "b": {},
          "c": "text"
        }
        """);

    assertEquals("{\"a\":[1,-2.5e3,true,false,null],\"b\":{},\"c\":\"text\"}", json.value().getText());
  }


  @Test
  @DisplayName("Missing token is reported at the token following the expected location")
  void parserErrorMissingToken()
  {
    var exception = assertThrows(SyntaxErrorException.class, () ->
        compiler.parseJson("{\"a\" 1}"));

    assertEquals("""
          {"a" 1}
               ~
        """, exception.getFormattedMessage());
    assertEquals("missing ':' at '1'", exception.getErrorMessage());
    assertNull(exception.getCause());
  }


  @Test
  @DisplayName("Error reported by a listener for a parser rule context marks the complete context")
  void listenerErrorForContext()
  {
    var exception = assertThrows(SyntaxErrorException.class, () ->
        compiler.parseJson("{\"toolong\": 1}"));

    assertEquals("""
          {"toolong": 1}
           ~~~~~~~~~~~~
        """, exception.getFormattedMessage());
    assertEquals("key must not be longer than 4 characters", exception.getErrorMessage());
    assertNull(exception.getCause());
  }


  @Test
  @DisplayName("Unterminated string is reported at EOF and the incomplete token is marked")
  void lexerErrorUnterminatedString()
  {
    var exception = assertThrows(SyntaxErrorException.class, () ->
        compiler.parseJson("[\"abc"));

    assertEquals("""
          ["abc
           ~~~~
        """, exception.getFormattedMessage());
    assertEquals("token recognition error at: <EOF>", exception.getErrorMessage());
    assertInstanceOf(LexerNoViableAltException.class, exception.getCause());
  }


  @Test
  @DisplayName("No viable alternative")
  void parserErrorNoViableAlternative()
  {
    var exception = assertThrows(SyntaxErrorException.class, () ->
        compiler.parseJson("{:}"));

    assertEquals("""
          {:}
           ~
        """, exception.getFormattedMessage());
    assertEquals("no viable alternative at input '{:'", exception.getErrorMessage());
    assertInstanceOf(NoViableAltException.class, exception.getCause());
  }


  @Test
  @DisplayName("Unwanted token")
  void parserErrorUnwantedToken()
  {
    var exception = assertThrows(SyntaxErrorException.class, () ->
        compiler.parseJson("{\"test\":3}3"));

    assertEquals("""
          {"test":3}3
                    ~
        """, exception.getFormattedMessage());
    assertEquals("extraneous input '3' expecting <EOF>", exception.getErrorMessage());
    assertNull(exception.getCause());
  }


  @Test
  @DisplayName("Mismatched input")
  void parserMismatchedInput()
  {
    var exception = assertThrows(SyntaxErrorException.class, () ->
        compiler.parseJson("{\"test\""));

    assertEquals("""
          {"test"
                 ~
        """, exception.getFormattedMessage());
    assertEquals("mismatched input <EOF> expecting ':'", exception.getErrorMessage());
    assertInstanceOf(InputMismatchException.class, exception.getCause());
  }


  @Test
  @DisplayName("Token recognition error")
  void parserTokenRecognitionError()
  {
    var exception = assertThrows(SyntaxErrorException.class, () ->
        compiler.parseJson("."));

    assertEquals("""
          .
          ~
        """, exception.getFormattedMessage());
    assertEquals("token recognition error at: '.'", exception.getErrorMessage());
    assertInstanceOf(LexerNoViableAltException.class, exception.getCause());
  }
}
