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
package de.sayayi.lib.antlr4.walker;

import de.sayayi.lib.antlr4.JSONBaseListener;
import de.sayayi.lib.antlr4.JSONLexer;
import de.sayayi.lib.antlr4.JSONParser;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.ConsoleErrorListener;
import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.tree.ErrorNode;
import org.antlr.v4.runtime.tree.ParseTreeListener;
import org.antlr.v4.runtime.tree.TerminalNode;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Stream;

import static de.sayayi.lib.antlr4.walker.Walker.*;
import static org.antlr.v4.runtime.CharStreams.fromString;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.params.provider.Arguments.arguments;


/**
 * @author Jeroen Gremmen
 * @since 0.7.1
 */
@DisplayName("Parse tree walkers")
class WalkerTest
{
  private static final Predicate<String> ALL_CALLBACKS = event -> true;
  private static final Predicate<String> RULE_ENTER = event -> event.startsWith("enter ");
  private static final Predicate<String> RULE_EXIT = event -> event.startsWith("exit ");


  static Stream<Arguments> walkerCallbackCases()
  {
    final var inputs = List.of(
        "{\"a\": [1, {\"b\": null}, []], \"c\": true}",
        // the extraneous token '2' is recovered by ANTLR's default error strategy and becomes an error node
        "{\"a\": 1 2}");

    return inputs.stream().flatMap(input -> Stream.of(
        arguments(WALK_FULL_HEAP, input, ALL_CALLBACKS),
        arguments(WALK_ENTER_RULES_HEAP, input, RULE_ENTER),
        arguments(WALK_EXIT_RULES_HEAP, input, RULE_EXIT),
        arguments(WALK_ENTER_AND_EXIT_RULES_HEAP, input, RULE_ENTER.or(RULE_EXIT))));
  }


  @ParameterizedTest(name = "{0}: {1}")
  @MethodSource("walkerCallbackCases")
  @DisplayName("Walker invokes its listener callbacks in the same order as ANTLR's recursive walker")
  void walkerCallbackOrder(Walker walker, String input, Predicate<String> invokedCallbacks)
  {
    final var tree = parse(input);

    final var reference = new RecordingListener();
    org.antlr.v4.runtime.tree.ParseTreeWalker.DEFAULT.walk(reference, tree);
    final var expected = reference.events.stream().filter(invokedCallbacks).toList();

    final var recorder = new RecordingListener();
    walker.walk(recorder, tree);

    assertFalse(expected.isEmpty());
    assertEquals(expected, recorder.events);
  }


  static Stream<Arguments> deepTreeCases()
  {
    return Stream.of(
        arguments(WALK_FULL_HEAP, true, true),
        arguments(WALK_ENTER_RULES_HEAP, true, false),
        arguments(WALK_EXIT_RULES_HEAP, false, true),
        arguments(WALK_ENTER_AND_EXIT_RULES_HEAP, true, true));
  }


  @ParameterizedTest(name = "{0}")
  @MethodSource("deepTreeCases")
  @DisplayName("Walker traverses a deeply nested parse tree without stack overflow")
  void walkDeepTree(Walker walker, boolean entersRules, boolean exitsRules)
  {
    final var depth = 100_000;
    final var root = new CountingContext(null);

    ParserRuleContext ctx = root;
    for(var n = 1; n < depth; n++)
    {
      final var child = new CountingContext(ctx);
      ctx.addChild(child);
      ctx = child;
    }

    final var counter = new CountingListener();
    walker.walk(counter, root);

    assertAll(
        () -> assertEquals(entersRules ? depth : 0, counter.enters),
        () -> assertEquals(exitsRules ? depth : 0, counter.exits));
  }


  private static @NotNull JSONParser.JsonContext parse(@NotNull String input)
  {
    final var lexer = new JSONLexer(fromString(input));
    lexer.removeErrorListener(ConsoleErrorListener.INSTANCE);

    final var parser = new JSONParser(new CommonTokenStream(lexer));
    parser.removeErrorListener(ConsoleErrorListener.INSTANCE);

    return parser.json();
  }




  private static final class RecordingListener extends JSONBaseListener
  {
    private final List<String> events = new ArrayList<>();


    @Override public void enterEveryRule(ParserRuleContext ctx) { events.add("enterEveryRule " + ruleName(ctx)); }
    @Override public void exitEveryRule(ParserRuleContext ctx) { events.add("exitEveryRule " + ruleName(ctx)); }
    @Override public void visitTerminal(TerminalNode node) { events.add("terminal " + node.getText()); }
    @Override public void visitErrorNode(ErrorNode node) { events.add("error " + node.getText()); }

    @Override public void enterJson(JSONParser.JsonContext ctx) { events.add("enter json"); }
    @Override public void exitJson(JSONParser.JsonContext ctx) { events.add("exit json"); }
    @Override public void enterObj(JSONParser.ObjContext ctx) { events.add("enter obj"); }
    @Override public void exitObj(JSONParser.ObjContext ctx) { events.add("exit obj"); }
    @Override public void enterPair(JSONParser.PairContext ctx) { events.add("enter pair"); }
    @Override public void exitPair(JSONParser.PairContext ctx) { events.add("exit pair"); }
    @Override public void enterArr(JSONParser.ArrContext ctx) { events.add("enter arr"); }
    @Override public void exitArr(JSONParser.ArrContext ctx) { events.add("exit arr"); }
    @Override public void enterValue(JSONParser.ValueContext ctx) { events.add("enter value " + ctx.getText()); }
    @Override public void exitValue(JSONParser.ValueContext ctx) { events.add("exit value " + ctx.getText()); }


    private static @NotNull String ruleName(@NotNull ParserRuleContext ctx) {
      return JSONParser.ruleNames[ctx.getRuleIndex()];
    }
  }




  private static final class CountingContext extends ParserRuleContext
  {
    private CountingContext(ParserRuleContext parent) {
      super(parent, 0);
    }


    @Override
    public void enterRule(ParseTreeListener listener) {
      ((CountingListener)listener).enters++;
    }


    @Override
    public void exitRule(ParseTreeListener listener) {
      ((CountingListener)listener).exits++;
    }
  }




  private static final class CountingListener implements ParseTreeListener
  {
    private int enters;
    private int exits;


    @Override public void visitTerminal(TerminalNode node) {}
    @Override public void visitErrorNode(ErrorNode node) {}
    @Override public void enterEveryRule(ParserRuleContext ctx) {}
    @Override public void exitEveryRule(ParserRuleContext ctx) {}
  }
}
