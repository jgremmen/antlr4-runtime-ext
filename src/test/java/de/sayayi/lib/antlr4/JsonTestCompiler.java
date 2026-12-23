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
import de.sayayi.lib.antlr4.syntax.SyntaxErrorFormatter;
import de.sayayi.lib.antlr4.walker.Walker;
import org.antlr.v4.runtime.BufferedTokenStream;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.Vocabulary;
import org.jetbrains.annotations.NotNull;

import static de.sayayi.lib.antlr4.JSONParser.*;
import static de.sayayi.lib.antlr4.walker.Walker.WALK_EXIT_RULES_HEAP;


/**
 * @author Jeroen Gremmen
 * @since 0.5.3
 */
final class JsonTestCompiler extends AbstractAntlr4Parser
{
  private static final Vocabulary VOCABULARY = new AbstractVocabulary() {
    @Override
    protected void addTokens()
    {
      add(EOF, "<EOF>", "EOF");
      add(STRING, "<string>", "STRING");
      add(NUMBER, "<number>", "NUMBER");
      add(WS, "<whitespace>", "WS");
      add(T__0, "'{'", "LBRACE");
      add(T__1, "','", "COMMA");
      add(T__2, "'}'", "RBRACE");
      add(T__3, "':'", "COLON");
      add(T__4, "'['", "LBRACKET");
      add(T__5, "']'", "RBRACKET");
      add(T__6, "'true'", "TRUE");
      add(T__7, "'false'", "FALSE");
      add(T__8, "'null'", "NULL");
    }
  };

  private static final SyntaxErrorFormatter SYNTAX_ERROR_FORMATTER =
      new GenericSyntaxErrorFormatter(2, 1, 1 ,2) {
        @Override
        protected char getMarker() {
          return '~';
        }
      };


  public JsonTestCompiler() {
    super(SYNTAX_ERROR_FORMATTER);
  }


  public @NotNull JsonContext parseJson(@NotNull String text) {
    return parse(new Lexer(text), Parser::new, JSONParser::json, new Listener(), ctx -> ctx);
  }




  private static final class Lexer extends JSONLexer
  {
    public Lexer(@NotNull String message) {
      super(CharStreams.fromString(message));
    }


    @Override
    public Vocabulary getVocabulary() {
      return JsonTestCompiler.VOCABULARY;
    }
  }




  private static final class Parser extends JSONParser
  {
    public Parser(@NotNull Lexer lexer) {
      super(new BufferedTokenStream(lexer));
    }


    @Override
    public Vocabulary getVocabulary() {
      return JsonTestCompiler.VOCABULARY;
    }
  }




  private final class Listener extends JSONBaseListener implements WalkerSupplier
  {
    @Override
    public @NotNull Walker getWalker() {
      return WALK_EXIT_RULES_HEAP;
    }


    @Override
    public void exitObj(ObjContext ctx)
    {
      final var pairs = ctx.pair();

      if (pairs.size() > 3)
      {
        syntaxError("object size must be <= 3")
            .withStart(pairs.get(3))
            .withStop(pairs.getLast())
            .report();
      }
    }


    @Override
    public void exitPair(PairContext ctx)
    {
      // key length without the enclosing quotes
      if (ctx.STRING().getText().length() - 2 > 4)
        syntaxError("key must not be longer than 4 characters").with(ctx).report();
    }
  }
}
