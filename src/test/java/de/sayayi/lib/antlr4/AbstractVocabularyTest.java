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

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static org.antlr.v4.runtime.Token.EOF;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.params.provider.Arguments.arguments;


/**
 * @author Jeroen Gremmen
 * @since 0.7.1
 */
@DisplayName("Abstract vocabulary")
class AbstractVocabularyTest
{
  private static final AbstractVocabulary VOCABULARY = new AbstractVocabulary() {
    @Override
    protected void addTokens()
    {
      add(1, "'while'", "WHILE");
      add(2, "<number>", "NUMBER");
      add(5, "'-'", "DASH");
      add(2, "<integer>", "INTEGER");  // overwrites token type 2
    }
  };


  static Stream<Arguments> tokenNameCases()
  {
    return Stream.of(
        arguments(EOF, "<EOF>", "EOF", "<EOF>"),
        arguments(1, "'while'", "WHILE", "'while'"),
        arguments(2, "<integer>", "INTEGER", "<integer>"),
        arguments(5, "'-'", "DASH", "'-'"),
        arguments(3, null, null, "3"));
  }


  @ParameterizedTest(name = "token type {0}")
  @MethodSource("tokenNameCases")
  @DisplayName("Token names are taken from the last registration, unknown token types have a numeric display name")
  void tokenNames(int tokenType, String expectedLiteral, String expectedSymbol, String expectedDisplayName)
  {
    assertAll(
        () -> assertEquals(expectedLiteral, VOCABULARY.getLiteralName(tokenType)),
        () -> assertEquals(expectedSymbol, VOCABULARY.getSymbolicName(tokenType)),
        () -> assertEquals(expectedDisplayName, VOCABULARY.getDisplayName(tokenType)));
  }


  @Test
  @DisplayName("getMaxTokenType() returns the highest registered token type")
  void maxTokenType() {
    assertEquals(5, VOCABULARY.getMaxTokenType());
  }


  @Test
  @DisplayName("The default EOF token names can be overwritten in addTokens()")
  void overwriteEOF()
  {
    final var vocabulary = new AbstractVocabulary() {
      @Override
      protected void addTokens() {
        add(EOF, "<end of input>", "END");
      }
    };

    assertAll(
        () -> assertEquals("<end of input>", vocabulary.getLiteralName(EOF)),
        () -> assertEquals("END", vocabulary.getSymbolicName(EOF)),
        () -> assertEquals(EOF, vocabulary.getMaxTokenType()));
  }


  @Test
  @DisplayName("Adding a token after construction is rejected with IllegalStateException")
  void sealedAfterConstruction()
  {
    final var exception = assertThrows(IllegalStateException.class, () -> VOCABULARY.add(6, "'+'", "PLUS"));

    assertEquals("vocabulary cannot be modified", exception.getMessage());
    assertNull(VOCABULARY.getLiteralName(6));
  }


  static Stream<Arguments> nullNameCases()
  {
    return Stream.of(
        arguments(null, "SIX", "literal must not be null"),
        arguments("'+'", null, "symbol must not be null"));
  }


  @ParameterizedTest(name = "{2}")
  @MethodSource("nullNameCases")
  @DisplayName("add() rejects a null literal or symbol, so getDisplayName() never returns null")
  void addRejectsNull(String literal, String symbol, String expectedMessage)
  {
    final var exception = assertThrows(NullPointerException.class, () -> new AbstractVocabulary() {
      @Override
      protected void addTokens() {
        add(6, literal, symbol);
      }
    });

    assertEquals(expectedMessage, exception.getMessage());
  }


  @Test
  @DisplayName("toString() lists all token types with their literal names in ascending order")
  void vocabularyToString()
  {
    assertEquals("Vocabulary[{token=-1,literal=<EOF>},{token=1,literal='while'},{token=2,literal=<integer>}," +
        "{token=5,literal='-'}]", VOCABULARY.toString());
  }
}
