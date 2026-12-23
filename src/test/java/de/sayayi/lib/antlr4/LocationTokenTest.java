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

import org.antlr.v4.runtime.CharStream;
import org.antlr.v4.runtime.CommonTokenFactory;
import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.misc.Pair;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static org.antlr.v4.runtime.CharStreams.fromString;
import static org.antlr.v4.runtime.Token.DEFAULT_CHANNEL;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.params.provider.Arguments.arguments;


/**
 * @author Jeroen Gremmen
 * @since 0.7.1
 */
@DisplayName("Location token")
class LocationTokenTest
{
  private static final CharStream INPUT = fromString("{\"a\": 1}");


  static Stream<Arguments> parserRuleContextCases()
  {
    return Stream.of(
        arguments("multiple tokens", token(0, 0), token(7, 7), 0, 7, "{\"a\": 1}"),
        arguments("single token", token(1, 3), token(1, 3), 1, 3, "\"a\""),
        arguments("no stop token", token(1, 3), null, 1, 0, ""),
        arguments("stop token before start token", token(6, 6), token(4, 4), 6, 5, ""));
  }


  @ParameterizedTest(name = "{0}")
  @MethodSource("parserRuleContextCases")
  @DisplayName("Context location spans from the start token to the stop token, or is empty if nothing was matched")
  void fromParserRuleContext(String description, Token start, Token stop, int expectedStartIndex,
                             int expectedStopIndex, String expectedText)
  {
    final var ctx = new ParserRuleContext();
    ctx.start = start;
    ctx.stop = stop;

    final var locationToken = new LocationToken(ctx);

    assertAll(
        () -> assertEquals(1, locationToken.getLine()),
        () -> assertEquals(start.getCharPositionInLine(), locationToken.getCharPositionInLine()),
        () -> assertEquals(expectedStartIndex, locationToken.getStartIndex()),
        () -> assertEquals(expectedStopIndex, locationToken.getStopIndex()),
        () -> assertEquals(expectedText, locationToken.getText()));
  }


  @Test
  @DisplayName("Context without start token is rejected with IllegalArgumentException")
  void fromParserRuleContextWithoutStartToken()
  {
    final var ctx = new ParserRuleContext();
    ctx.stop = token(1, 3);

    assertThrows(IllegalArgumentException.class, () -> new LocationToken(ctx));
  }


  @Test
  @DisplayName("Location token created from a source position reports it and constant values for other properties")
  void fromSourcePosition()
  {
    final var locationToken = new LocationToken(INPUT, 1, 1, 1, 3);

    assertAll(
        () -> assertSame(INPUT, locationToken.getInputStream()),
        () -> assertEquals(1, locationToken.getLine()),
        () -> assertEquals(1, locationToken.getCharPositionInLine()),
        () -> assertEquals(1, locationToken.getStartIndex()),
        () -> assertEquals(3, locationToken.getStopIndex()),
        () -> assertEquals("\"a\"", locationToken.getText()),
        () -> assertEquals(Token.INVALID_TYPE, locationToken.getType()),
        () -> assertEquals(DEFAULT_CHANNEL, locationToken.getChannel()),
        () -> assertEquals(-1, locationToken.getTokenIndex()),
        () -> assertNull(locationToken.getTokenSource()));
  }


  static Stream<Arguments> toStringCases()
  {
    return Stream.of(
        arguments("{\"a\": 1}", 1, 3, "[@-1,1:3='\"a\"',1:1]"),
        arguments("a\n\tb\r", 0, 4, "[@-1,0:4='a\\n\\tb\\r',1:0]"));
  }


  @ParameterizedTest(name = "{3}")
  @MethodSource("toStringCases")
  @DisplayName("toString() shows index range, escaped text and position like CommonToken")
  void locationTokenToString(String input, int startIndex, int stopIndex, String expected)
  {
    final var locationToken = new LocationToken(fromString(input), 1, startIndex, startIndex, stopIndex);

    assertEquals(expected, locationToken.toString());
  }


  private static @NotNull Token token(int startIndex, int stopIndex)
  {
    // single line input: the char position in line equals the start index
    return CommonTokenFactory.DEFAULT.create(new Pair<>(null, INPUT), 0, null,
        DEFAULT_CHANNEL, startIndex, stopIndex, 1, startIndex);
  }
}
