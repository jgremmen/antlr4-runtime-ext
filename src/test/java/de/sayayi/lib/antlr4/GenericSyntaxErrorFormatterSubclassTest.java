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

import de.sayayi.lib.antlr4.syntax.GenericSyntaxErrorFormatter;
import org.antlr.v4.runtime.CommonTokenFactory;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.misc.Pair;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.antlr.v4.runtime.CharStreams.fromString;
import static org.antlr.v4.runtime.Token.DEFAULT_CHANNEL;
import static org.junit.jupiter.api.Assertions.assertEquals;


/**
 * Tests {@link GenericSyntaxErrorFormatter} subclasses from outside the formatter's package. This test must stay in a
 * different package than the formatter: protected constructors and members behave differently within the package.
 *
 * @author Jeroen Gremmen
 * @since 0.7.1
 */
@DisplayName("Generic syntax error formatter subclass in another package")
class GenericSyntaxErrorFormatterSubclassTest
{
  @Test
  @DisplayName("Overridden getStartLocation() and getStopLocation() can create locations at arbitrary positions")
  void customLocations()
  {
    final var formatter = new GenericSyntaxErrorFormatter(8, 0, 0, 0) {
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
    final var inputStream = fromString("abc defgh ijk");
    final var startToken = CommonTokenFactory.DEFAULT.create(new Pair<>(null, inputStream), 0, null,
        DEFAULT_CHANNEL, 4, 8, 1, 4);
    final var stopToken = CommonTokenFactory.DEFAULT.create(new Pair<>(null, inputStream), 0, null,
        DEFAULT_CHANNEL, 10, 12, 1, 10);

    assertEquals("""
        abc defgh ijk
               ^^^^
        """, formatter.format(startToken, stopToken, null));
  }
}
