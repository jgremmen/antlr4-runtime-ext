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

/**
 * Extensions and utilities for the ANTLR4 runtime library.
 * <p>
 * This module provides an abstract framework for building ANTLR4-based parsers with integrated syntax error handling,
 * custom vocabularies, and optimized parse tree walking. It simplifies the typical boilerplate involved in setting up
 * lexers, parsers, error listeners, and tree walkers.
 * <p>
 * The module exports the following packages:
 * <ul>
 *   <li>
 *     {@link de.sayayi.lib.antlr4} - core framework classes including the abstract parser base class, custom vocabulary
 *     support, and location token implementation
 *   </li>
 *   <li>
 *     {@link de.sayayi.lib.antlr4.syntax} - syntax error reporting and formatting utilities that produce human-readable
 *     error messages with visual source context
 *   </li>
 *   <li>
 *     {@link de.sayayi.lib.antlr4.walker} - optimized heap-based parse tree walkers that prevent stack overflows on
 *     deeply nested parse trees
 *   </li>
 * </ul>
 */
@SuppressWarnings({"requires-automatic", "requires-transitive-automatic"})
module de.sayayi.lib.antlr
{
  requires transitive org.antlr.antlr4.runtime;

  requires static org.jetbrains.annotations;

  exports de.sayayi.lib.antlr4;
  exports de.sayayi.lib.antlr4.walker;
  exports de.sayayi.lib.antlr4.syntax;
}
