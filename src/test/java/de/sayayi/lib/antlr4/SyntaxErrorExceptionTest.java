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
import org.antlr.v4.runtime.CommonToken;
import org.antlr.v4.runtime.Token;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.ByteArrayOutputStream;
import java.io.NotSerializableException;
import java.io.ObjectOutputStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.params.provider.Arguments.arguments;


/**
 * @author Jeroen Gremmen
 * @since 0.7.1
 */
@DisplayName("Syntax error exception")
class SyntaxErrorExceptionTest
{
  private static final Token TOKEN = new CommonToken(1, "x");


  static Stream<Arguments> nullArgumentCases()
  {
    return Stream.of(
        arguments(null, TOKEN, "formatted", "error", "startToken must not be null"),
        arguments(TOKEN, null, "formatted", "error", "stopToken must not be null"),
        arguments(TOKEN, TOKEN, null, "error", "formattedMessage must not be null"),
        arguments(TOKEN, TOKEN, "formatted", null, "errorMessage must not be null"));
  }


  @ParameterizedTest(name = "{4}")
  @MethodSource("nullArgumentCases")
  @DisplayName("The constructor rejects null tokens and messages")
  @SuppressWarnings("ThrowableNotThrown")
  void nullArguments(Token startToken, Token stopToken, String formattedMessage, String errorMessage,
                     String expectedMessage)
  {
    final var exception = assertThrows(NullPointerException.class,
        () -> new SyntaxErrorException(startToken, stopToken, formattedMessage, errorMessage, null));

    assertEquals(expectedMessage, exception.getMessage());
  }


  @Test
  @DisplayName("The cause is optional and the message combines error message and formatted message")
  void withoutCause()
  {
    final var exception = new SyntaxErrorException(TOKEN, TOKEN, "  x\n  ~\n", "error", null);

    assertAll(
        () -> assertNull(exception.getCause()),
        () -> assertSame(TOKEN, exception.getStartToken()),
        () -> assertSame(TOKEN, exception.getStopToken()),
        () -> assertEquals("error", exception.getErrorMessage()),
        () -> assertEquals("""
            error

              x
              ~
            """, exception.getMessage()));
  }


  @Test
  @DisplayName("The message consists of the error message only if the formatted message is empty")
  void emptyFormattedMessage()
  {
    final var exception = new SyntaxErrorException(TOKEN, TOKEN, "", "error", null);

    assertAll(
        () -> assertEquals("", exception.getFormattedMessage()),
        () -> assertEquals("error", exception.getMessage()));
  }


  static Stream<Arguments> serializationCases()
  {
    return Stream.of(
        arguments("SyntaxErrorException", new SyntaxErrorException(TOKEN, TOKEN, "x", "error", null)),
        arguments("subclass", new SyntaxErrorException(TOKEN, TOKEN, "x", "error", null) {}));
  }


  @ParameterizedTest(name = "{0}")
  @MethodSource("serializationCases")
  @DisplayName("Serialization is rejected with a NotSerializableException naming the exception class")
  void serializationRejected(String description, SyntaxErrorException syntaxErrorException)
  {
    final var exception = assertThrows(NotSerializableException.class,
        () -> new ObjectOutputStream(new ByteArrayOutputStream()).writeObject(syntaxErrorException));

    assertEquals(syntaxErrorException.getClass().getName() +
        " is not serializable, as it refers to ANTLR tokens, input streams and recognizers", exception.getMessage());
  }
}
