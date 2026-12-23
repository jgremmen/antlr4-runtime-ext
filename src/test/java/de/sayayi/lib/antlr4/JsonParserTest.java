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

import de.sayayi.lib.antlr4.syntax.SyntaxErrorException;
import org.antlr.v4.runtime.InputMismatchException;
import org.antlr.v4.runtime.LexerNoViableAltException;
import org.antlr.v4.runtime.NoViableAltException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.params.provider.Arguments.arguments;


/**
 * @author Jeroen Gremmen
 * @since 0.5.3
 */
@DisplayName("JSON parser")
class JsonParserTest
{
  private final JsonTestCompiler compiler = new JsonTestCompiler();


  static Stream<Arguments> syntaxErrorCases()
  {
    return Stream.of(
        // lexer errors
        arguments("Unknown character is reported as token recognition error",
            ".", """
              .
              ~
            """, "token recognition error at: '.'", LexerNoViableAltException.class),
        arguments("Lexer error on a single line marks the offending character",
            "{ \"test\": true, antlr:5 }", """
              { "test": true, antlr:5 }
                              ~
            """, "token recognition error at: 'a'", LexerNoViableAltException.class),
        arguments("Lexer error on multiple lines shows numbered context lines",
            """
            {
              "data": 4.5e-3,
              "test": ull,
              "more": true \s
            }\
            """, """
              2:   "data": 4.5e-3,
              3:   "test": ull,
                           ~
              4:   "more": true
            """, "token recognition error at: 'u'", LexerNoViableAltException.class),
        arguments("Unterminated string is reported at EOF and the incomplete token is marked",
            "[\"abc", """
              ["abc
               ~~~~
            """, "token recognition error at: <EOF>", LexerNoViableAltException.class),
        arguments("Supplementary character before the error occupies a single marker column",
            "[\"😀\", x]", """
              ["😀", x]
                    ~
            """, "token recognition error at: 'x'", LexerNoViableAltException.class),

        // parser errors
        arguments("No viable alternative is reported at the offending token",
            "{:}", """
              {:}
               ~
            """, "no viable alternative at input '{:'", NoViableAltException.class),
        arguments("Unwanted token is reported as extraneous input without cause",
            "{\"test\":3}3", """
              {"test":3}3
                        ~
            """, "extraneous input '3' expecting <EOF>", null),
        arguments("Error on the last line of newline-terminated input shows no extra empty line",
            """
            {"test":3}3
            """, """
              {"test":3}3
                        ~
            """, "extraneous input '3' expecting <EOF>", null),
        arguments("Missing token is reported at the token following the expected location",
            "{\"a\" 1}", """
              {"a" 1}
                   ~
            """, "missing ':' at '1'", null),
        arguments("Mismatched input at EOF marks the position after the last token",
            "{\"test\"", """
              {"test"
                     ~
            """, "mismatched input <EOF> expecting ':'", InputMismatchException.class),
        arguments("Error at EOF on a line containing a tab marks the position after the expanded tab",
            "{\t\"test\"", """
              { "test"
                      ~
            """, "mismatched input <EOF> expecting ':'", InputMismatchException.class),
        arguments("Error at EOF after a trailing line break marks the empty last line",
            """
            {"test"
            """, """
              1: {"test"
              2:\s
                 ~
            """, "mismatched input <EOF> expecting ':'", InputMismatchException.class),

        // errors reported by the listener
        arguments("Error reported by a listener for a parser rule context marks the complete context",
            "{\"toolong\": 1}", """
              {"toolong": 1}
               ~~~~~~~~~~~~
            """, "key must not be longer than 4 characters", null),
        arguments("Error reported by a listener for a token range marks all lines of the range",
            """
            {
              "a": 1,
              "b": 2,
              "c": 3,
              "d": 4,
              "e": 5 \s
            }\
            """, """
              4:   "c": 3,
              5:   "d": 4,
                   ~~~~~~~
              6:   "e": 5
                   ~~~~~~
              7: }
            """, "object size must be <= 3", null),
        arguments("Multi-line error on tab-indented input is marked like on space-indented input",
            """
            {
            \t"a": 1,
            \t"b": 2,
            \t"c": 3,
            \t"d": 4,
            \t"e": 5
            }\
            """, """
              4:   "c": 3,
              5:   "d": 4,
                   ~~~~~~~
              6:   "e": 5
                   ~~~~~~
              7: }
            """, "object size must be <= 3", null),
        arguments("Error range ending in a token with supplementary characters is marked up to its last character",
            """
            {
              "a": 1,
              "b": 2,
              "c": 3,
              "d": 4,
              "e": "😀😀"
            }\
            """, """
              4:   "c": 3,
              5:   "d": 4,
                   ~~~~~~~
              6:   "e": "😀😀"
                   ~~~~~~~~~
              7: }
            """, "object size must be <= 3", null));
  }


  @ParameterizedTest(name = "{0}")
  @MethodSource("syntaxErrorCases")
  @DisplayName("parseJson() throws a SyntaxErrorException with formatted location, error message and cause")
  void syntaxError(String description, String input, String expectedFormattedMessage, String expectedErrorMessage,
                   Class<? extends Exception> expectedCauseType)
  {
    final var exception = assertThrows(SyntaxErrorException.class, () -> compiler.parseJson(input));

    assertAll(
        () -> assertEquals(expectedFormattedMessage, exception.getFormattedMessage()),
        () -> assertEquals(expectedErrorMessage, exception.getErrorMessage()),
        () -> {
          if (expectedCauseType == null)
            assertNull(exception.getCause());
          else
            assertInstanceOf(expectedCauseType, exception.getCause());
        });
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
}
