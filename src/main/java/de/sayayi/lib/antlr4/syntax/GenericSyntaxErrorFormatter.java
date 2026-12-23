/*
 * Copyright 2022 Jeroen Gremmen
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
package de.sayayi.lib.antlr4.syntax;

import org.antlr.v4.runtime.CharStream;
import org.antlr.v4.runtime.LexerNoViableAltException;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.misc.Interval;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Range;

import java.util.ArrayList;
import java.util.List;

import static java.lang.Character.charCount;
import static java.lang.Character.codePointAt;
import static java.lang.Character.isSpaceChar;
import static java.lang.Integer.MAX_VALUE;
import static java.lang.Math.*;
import static java.lang.System.arraycopy;
import static java.util.Arrays.fill;
import static java.util.Objects.requireNonNull;
import static org.antlr.v4.runtime.Token.EOF;


/**
 * A configurable syntax error formatter that produces human-readable error messages with visual context.
 * <p>
 * This formatter generates error messages that include surrounding source code lines with line numbers and visual
 * markers (typically carets) pointing to the exact location of the syntax error. The output helps users quickly
 * identify and understand what went wrong in their input.
 * <p>
 * The formatter is highly configurable, allowing control over:
 * <ul>
 *   <li>Tab size for proper alignment when displaying source code</li>
 *   <li>Number of context lines to show before and after the error</li>
 *   <li>Indentation or prefix for the formatted output</li>
 *   <li>Line number formatting and marker characters</li>
 * </ul>
 * <p>
 * The formatter reads the source lines from the input stream of the tokens that mark the syntax error. Therefore, both
 * tokens must provide an input stream ({@link Token#getInputStream()}) and originate from the same input stream. Tokens
 * created by an ANTLR lexer always do so.
 * <p>
 * The input stream must also provide random access to the complete input, as the streams created by
 * {@link org.antlr.v4.runtime.CharStreams CharStreams} do. Streams that only buffer part of the input, like
 * {@link org.antlr.v4.runtime.UnbufferedCharStream UnbufferedCharStream}, are not supported.
 * <p>
 * Tokens or input streams that do not meet these requirements are rejected with an exception.
 * <p>
 * Example output:
 * <pre>
 * 5: { "test" : 12, bool: true }
 *                   ^^^^
 * </pre>
 *
 * @author Jeroen Gremmen
 * @since 0.3.0
 *
 * @see SyntaxErrorFormatter
 */
public class GenericSyntaxErrorFormatter implements SyntaxErrorFormatter
{
  /** Number of code points read from the input stream at once. */
  private static final int INPUT_CHUNK_SIZE = 8192;

  private final int tabSize;
  private final int showLinesBefore;
  private final int showLinesAfter;
  private final String prefix;


  /**
   * Creates a formatter with the specified configuration using an indentation level.
   * <p>
   * The indent parameter specifies how many spaces to prepend before each line of the formatted output.
   *
   * @param tabSize          the number of spaces to use when expanding tab characters, must be at least 1
   * @param showLinesBefore  the number of context lines to show before the error line, must be non-negative
   * @param showLinesAfter   the number of context lines to show after the error line, must be non-negative
   * @param indent           the number of spaces to indent the formatted output, must be non-negative
   *
   * @throws IllegalArgumentException  if {@code tabSize} is less than 1 or {@code showLinesBefore},
   *                                   {@code showLinesAfter} or {@code indent} is negative
   */
  public GenericSyntaxErrorFormatter(int tabSize, int showLinesBefore, int showLinesAfter, int indent) {
    this(tabSize, showLinesBefore, showLinesAfter, prefixFromIndent(indent));
  }


  /**
   * Creates a formatter with the specified configuration using a custom prefix string.
   * <p>
   * The prefix is prepended to each line of the formatted output, allowing for custom indentation or decorative
   * elements.
   *
   * @param tabSize          the number of spaces to use when expanding tab characters, must be at least 1
   * @param showLinesBefore  the number of context lines to show before the error line, must be non-negative
   * @param showLinesAfter   the number of context lines to show after the error line, must be non-negative
   * @param prefix           the string to prepend to each output line, not {@code null}
   *
   * @throws IllegalArgumentException  if {@code tabSize} is less than 1 or {@code showLinesBefore} or
   *                                   {@code showLinesAfter} is negative
   * @throws NullPointerException      if {@code prefix} is {@code null}
   */
  public GenericSyntaxErrorFormatter(int tabSize, int showLinesBefore, int showLinesAfter, @NotNull String prefix)
  {
    if ((this.tabSize = tabSize) < 1)
      throw new IllegalArgumentException("tabSize must be at least 1");
    if ((this.showLinesBefore = showLinesBefore) < 0)
      throw new IllegalArgumentException("showLinesBefore must be at least 0");
    if ((this.showLinesAfter = showLinesAfter) < 0)
      throw new IllegalArgumentException("showLinesAfter must be at least 0");

    this.prefix = requireNonNull(prefix, "prefix must not be null");
  }


  /**
   * {@inheritDoc}
   * <p>
   * This implementation generates a multi-line message showing the relevant source code lines with line numbers and
   * visual markers indicating where the error occurred. The error can span a single token or multiple tokens across
   * lines.
   * <p>
   * The source lines are read from the input stream of the tokens, so both tokens must provide the same input stream,
   * and that stream must provide random access to the complete input.
   *
   * @throws IllegalArgumentException  if {@code startToken} or {@code stopToken} has no input stream, if both tokens
   *                                   originate from different input streams, or if the input stream does not provide
   *                                   access to the complete input (e.g. an unbuffered stream)
   */
  @Override
  public @NotNull String format(@NotNull Token startToken, @NotNull Token stopToken, Exception cause)
  {
    final var inputStream = requireInputStream(startToken, "start");
    if (requireInputStream(stopToken, "stop") != inputStream)
    {
      throw new IllegalArgumentException("start token " + startToken + " and stop token " + stopToken +
          " originate from different input streams");
    }

    requireRandomAccess(inputStream);

    final var startStopLocation = getStartStopLocation(startToken, stopToken);
    if (startStopLocation == null)
      return formatForMissingTokenLocation(cause);

    final var startLocation = startStopLocation[0];
    final var stopLocation = startStopLocation[1];
    final var startLine0Based = startLocation.line - 1;
    final var stopLine0Based = stopLocation.line - 1;
    final var formatStartLine0Based = max(startLine0Based - showLinesBefore, 0);

    // only the lines to be shown are kept; stopLine0Based + showLinesAfter may overflow
    final var lines = readInputLines(inputStream, formatStartLine0Based,
        stopLine0Based > MAX_VALUE - showLinesAfter
            ? MAX_VALUE
            : stopLine0Based + showLinesAfter);
    var lineCount = lines.count();

    // the empty "line" following a trailing line break is only relevant if the error is located on it (e.g. EOF)
    if (lineCount > 1 && lines.lastLineEmpty() && stopLine0Based < lineCount - 1)
      lineCount--;

    // stopLine0Based + showLinesAfter may overflow
    final var formatStopLine0Based = stopLine0Based >= lineCount - 1 - showLinesAfter
        ? lineCount - 1
        : stopLine0Based + showLinesAfter;

    final var lineNumberFormatter = getLineNumberFormatter(lineCount, formatStopLine0Based + 1);
    final var lineNumberFormatLength = lineNumberFormatter.format(1, false).length();
    final var text = new StringBuilder();

    for(var l = formatStartLine0Based; l <= formatStopLine0Based; l++)
    {
      final var line = lines.get(l);

      // one code point per display column, matching ANTLR's charPositionInLine which counts code points
      final var lineCodePoints = getLineCodePoints(line);
      final var markedLine = l >= startLine0Based && l <= stopLine0Based;
      var lineLength = lineCodePoints.length;

      text.append(prefix).append(lineNumberFormatter.format(l + 1, markedLine))
          .append(new String(lineCodePoints, 0, lineCodePoints.length)).append('\n');

      if (markedLine && !(l > startLine0Based && l < stopLine0Based && lineLength == 0))
      {
        text.append(prefix);

        // token locations refer to the raw line; translate them to columns in the tab expanded line
        final var rawLineChars = line.toCharArray();
        final var startColumn = startLine0Based == l
            ? adjustLocation(rawLineChars, startLocation.charPositionInLine) : 0;
        final var stopColumn = stopLine0Based == l
            ? adjustLocation(rawLineChars, stopLocation.charPositionInLine) : -1;

        if (startLine0Based == l)
          lineLength = max(startColumn + 1, lineLength);
        if (stopLine0Based == l)
          lineLength = max(stopColumn + 1, lineLength);

        final var marker = getMarker();
        var printMarker = false;

        for(var c = -lineNumberFormatLength;
            c < lineLength && !(stopLine0Based == l && c > stopColumn);
            c++)
        {
          if (c < 0 || (startLine0Based == l && c < startColumn))
            text.append(' ');
          else
          {
            printMarker |= c >= lineCodePoints.length || !isSpaceChar(lineCodePoints[c]);
            text.append(printMarker ? marker : ' ');
          }
        }

        if (l < stopLine0Based)
          while(text.charAt((lineLength = text.length()) - 1) == ' ')
            text.delete(lineLength - 1, lineLength);

        text.append('\n');
      }
    }

    return text.toString();
  }


  @Contract(pure = true)
  private static @NotNull CharStream requireInputStream(@NotNull Token token, @NotNull String tokenRole)
  {
    final var inputStream = token.getInputStream();
    if (inputStream == null)
    {
      throw new IllegalArgumentException(tokenRole + " token " + token + " has no input stream; " +
          "the syntax error formatter requires tokens with an input stream to display the source lines");
    }

    return inputStream;
  }


  /**
   * Reads the input in chunks, counting all lines but keeping only the lines in the given range. Like
   * {@code input.split("\r?\n", -1)}, lines are separated by {@code \n}, optionally preceded by {@code \r}.
   */
  @Contract(pure = true)
  private static @NotNull InputLines readInputLines(@NotNull CharStream inputStream, int firstLine0Based,
                                                    int lastLine0Based)
  {
    final var lines = new ArrayList<String>();
    final var line = new StringBuilder();
    var line0Based = 0;
    var lineLength = 0;

    try {
      for(int offset = 0, size = inputStream.size(), end; offset < size; offset = end)
      {
        end = size - offset > INPUT_CHUNK_SIZE ? offset + INPUT_CHUNK_SIZE : size;
        final var chunk = inputStream.getText(Interval.of(offset, end - 1));

        for(int i = 0, n = chunk.length(); i < n; i++)
        {
          final var ch = chunk.charAt(i);
          final var keepLine = line0Based >= firstLine0Based && line0Based <= lastLine0Based;

          if (ch != '\n')
          {
            lineLength++;
            if (keepLine)
              line.append(ch);
          }
          else
          {
            if (keepLine)
            {
              final var length = line.length();
              lines.add(line.substring(0, length > 0 && line.charAt(length - 1) == '\r' ? length - 1 : length));
              line.setLength(0);
            }

            line0Based++;
            lineLength = 0;
          }
        }
      }
    } catch(UnsupportedOperationException ex) {
      throw noRandomAccess(inputStream, ex);
    }

    if (line0Based >= firstLine0Based && line0Based <= lastLine0Based)
      lines.add(line.toString());

    return new InputLines(line0Based + 1, lineLength == 0, firstLine0Based, lines);
  }


  /**
   * Checks that the input stream provides access to the complete input by reading its first and last code point.
   */
  @Contract(pure = true)
  private static void requireRandomAccess(@NotNull CharStream inputStream)
  {
    try {
      final var size = inputStream.size();
      if (size > 0)
      {
        inputStream.getText(Interval.of(0, 0));
        inputStream.getText(Interval.of(size - 1, size - 1));
      }
    } catch(UnsupportedOperationException ex) {
      throw noRandomAccess(inputStream, ex);
    }
  }


  @Contract(pure = true)
  private static @NotNull IllegalArgumentException noRandomAccess(@NotNull CharStream inputStream,
                                                                 @NotNull UnsupportedOperationException ex)
  {
    return new IllegalArgumentException("input stream " + inputStream.getClass().getName() + " (source " +
        inputStream.getSourceName() + ") does not provide access to the complete input; the syntax error " +
        "formatter requires an input stream with random access, as created by CharStreams", ex);
  }


  @Contract(pure = true)
  private int[] getLineCodePoints(@NotNull String line)
  {
    if ((line = trimRight(line)).indexOf('\t') == -1)
      return line.codePoints().toArray();

    final var s = new StringBuilder();
    var p = 0;
    var spaces = new char[tabSize];
    fill(spaces, ' ');

    for(var codePoint: line.codePoints().toArray())
      if (codePoint == '\t')
      {
        var spacesToAdd = tabSize - (p % tabSize);
        s.append(spaces, 0, spacesToAdd);
        p += spacesToAdd;
      }
      else
      {
        s.appendCodePoint(codePoint);
        p++;
      }

    return s.codePoints().toArray();
  }


  /**
   * Provides a fallback error message when token location information is not available.
   * <p>
   * This method is called when neither token has a valid line and character position. It is not used for tokens without
   * an input stream, which are rejected by {@link #format(Token, Token, Exception) format}. The default implementation
   * returns the exception's string representation for lexer exceptions, or an empty string otherwise. Subclasses can
   * override this to provide custom fallback formatting.
   *
   * @param ex  the exception that occurred, may be {@code null}
   *
   * @return  a fallback error message, never {@code null}
   */
  @Contract(pure = true)
  protected @NotNull String formatForMissingTokenLocation(Exception ex)
  {
    if (ex instanceof LexerNoViableAltException)
      return ex.toString();

    return "";
  }


  /**
   * Creates a line number formatter.
   * <p>
   * The default implementation returns a formatter that produces "{@code <line>: }", where {@code <line>} is the
   * zero-padded line number, e.g. "{@code 06: }".
   *
   * @param lines     the number of lines that were supposed to be parsed ({@code 0}..{@code n})
   * @param stopLine  the highest line number to be displayed by the syntax error formatter ({@code 1}..{@code n})
   *
   * @return  line number formatter instance, never {@code null}
   *
   * @since 0.5.2
   */
  @Contract(pure = true)
  protected @NotNull LineNumberFormatter getLineNumberFormatter(int lines, int stopLine)
  {
    if (lines <= 1 || stopLine <= 1)
      return (lineNumber, markedLine) -> "";

    // digits = floor(1 + log10(stopLine))
    var digits = 1;
    for(var upperLimit = 10; stopLine >= upperLimit; digits++)
      upperLimit *= 10;

    return new DefaultLineNumberFormatter(digits, '0', null, ": ");
  }


  /**
   * Adjusts a character position to account for tab expansion.
   * <p>
   * This method calculates the actual display column of a character when tabs are expanded to spaces based on the
   * configured tab size. This ensures that error markers align correctly with the displayed source code.
   * Positions beyond the end of the line (e.g. EOF) are advanced by one column per character.
   * <p>
   * Like ANTLR's {@link Token#getCharPositionInLine()}, positions and display columns are counted in Unicode code
   * points, so a supplementary character (a surrogate pair in {@code line}) occupies a single position.
   *
   * @param line                the raw line characters (before tab expansion), not {@code null}
   * @param charPositionInLine  the original character position (in code points) in the source line
   *
   * @return  the adjusted display column position
   */
  @Contract(pure = true)
  protected int adjustLocation(char[] line, int charPositionInLine)
  {
    var p = 0;
    var n = 0;

    for(var i = 0; i < line.length && n < charPositionInLine; n++)
    {
      final var codePoint = codePointAt(line, i);

      if (codePoint == '\t')
        p = ((p / tabSize) + 1) * tabSize;
      else
        p++;

      i += charCount(codePoint);
    }

    return p + max(charPositionInLine - n, 0);
  }




  /**
   * The lines of the input needed to format a syntax error.
   *
   * @param count            the total number of lines in the input
   * @param lastLineEmpty    whether the last line is empty, i.e. the input ends with a line break or is empty
   * @param firstLine0Based  the 0-based number of the first kept line
   * @param keptLines        the kept lines, without line breaks
   */
  private record InputLines(int count, boolean lastLineEmpty, int firstLine0Based, @NotNull List<String> keptLines)
  {
    @Contract(pure = true)
    @NotNull String get(int line0Based) {
      return keptLines.get(line0Based - firstLine0Based);
    }
  }


  @Contract(pure = true)
  private Location[] getStartStopLocation(@NotNull Token startToken, @NotNull Token stopToken)
  {
    var startLocation = getStartLocation(startToken);
    var stopLocation = getStopLocation(stopToken);

    if (!startLocation.isValid() && !stopLocation.isValid())
      return null;

    if (startLocation.isValid() && !stopLocation.isValid())
      stopLocation = startLocation;
    else if (!startLocation.isValid() || stopLocation.compareTo(startLocation) < 0)
      startLocation = stopLocation;

    return new Location[] { startLocation, stopLocation };
  }


  /**
   * Extracts the starting location from a token.
   * <p>
   * Subclasses can override this to customize how start locations are determined.
   *
   * @param startToken  the token marking the error start, not {@code null}
   *
   * @return  the start location, never {@code null}
   */
  @Contract(pure = true)
  protected @NotNull Location getStartLocation(@NotNull Token startToken) {
    return new Location(startToken);
  }


  /**
   * Extracts the stopping location from a token.
   * <p>
   * For multi-character and multi-line tokens, this method adjusts the position to point to the last character of
   * the token. Subclasses can override this to customize how stop locations are determined.
   *
   * @param stopToken  the token marking the error end, not {@code null}
   *
   * @return  the stop location, never {@code null}
   */
  @Contract(pure = true)
  protected @NotNull Location getStopLocation(@NotNull Token stopToken)
  {
    var line = stopToken.getLine();
    var charPositionInLine = stopToken.getCharPositionInLine();

    if (stopToken.getType() != EOF)
    {
      final var text = stopToken
          .getInputStream()
          .getText(new Interval(stopToken.getStartIndex(), stopToken.getStopIndex()));

      if (!text.isEmpty())
      {
        // count code points, like ANTLR does for charPositionInLine
        final var codePoints = text.codePoints().toArray();

        for(int n = 0, l = codePoints.length - 1; n < l; n++)
        {
          final var c = codePoints[n];
          if (c != '\r')
          {
            if (c == '\n')
            {
              line++;
              charPositionInLine = 0;
            }
            else
              charPositionInLine++;
          }
        }
      }
    }

    return new Location(line, charPositionInLine);
  }


  /**
   * Returns the character used for marking error locations in the formatted output.
   * <p>
   * The default implementation returns {@code ^}. Subclasses can override this to use a different marker character.
   *
   * @return  the marker character
   */
  @Contract(pure = true)
  protected char getMarker() {
    return '^';
  }


  @Contract(pure = true)
  private @NotNull String trimRight(@NotNull String s)
  {
    final var chars = s.toCharArray();
    var len = chars.length;

    while(len > 0 && chars[len - 1] <= ' ')
      len--;

    return len < chars.length ? new String(chars, 0, len) : s;
  }


  @Contract(pure = true)
  private static @NotNull String prefixFromIndent(int indent)
  {
    if (indent < 0)
      throw new IllegalArgumentException("indent must be at least 0");

    if (indent == 0)
      return "";

    final var spaces = new char[indent];
    fill(spaces, ' ');

    return new String(spaces);
  }




  /**
   * Represents a position in the source code defined by a line number and character offset.
   * <p>
   * Instances are used by the formatter to track where errors start and end, and to correctly position visual markers
   * in the formatted output. Subclasses can create locations at arbitrary positions when overriding
   * {@link #getStartLocation(Token)} or {@link #getStopLocation(Token)}.
   * <p>
   * Locations are ordered by line number first and then by character position, consistent with {@code equals}.
   *
   * @param line                the line number, starting at 1; a smaller value makes the location invalid
   * @param charPositionInLine  the character position in the line, in code points and starting at 0; a negative value
   *                            makes the location invalid
   */
  protected record Location(int line, int charPositionInLine) implements Comparable<Location>
  {
    /**
     * Creates a location with the given line number and character position.
     *
     * @param line                the line number, starting at 1
     * @param charPositionInLine  the character position in the line, in code points and starting at 0
     */
    public Location {
    }


    /**
     * Creates a location from a token's line and character position.
     *
     * @param token  the token to extract position information from, not {@code null}
     */
    public Location(@NotNull Token token) {
      this(token.getLine(), token.getCharPositionInLine());
    }


    /**
     * Checks whether this location has valid line and position values.
     *
     * @return  {@code true} if the line number is at least 1 and the character position is non-negative
     */
    @Contract(pure = true)
    public boolean isValid() {
      return line >= 1 && charPositionInLine >= 0;
    }


    /**
     * Compares this location to another, ordering by line number first and then by character position.
     *
     * @param location  the location to compare to, not {@code null}
     *
     * @return  a negative value if this location precedes {@code location}, a positive value if it follows,
     *          or zero if both locations are equal
     */
    @Override
    public int compareTo(@NotNull Location location)
    {
      final var cmp = Integer.compare(line, location.line);
      return cmp != 0 ? cmp : Integer.compare(charPositionInLine, location.charPositionInLine);
    }


    /**
     * Returns a string representation of this location for debugging purposes.
     *
     * @return  a string describing the line and position, or an indication that the location is invalid
     */
    @Override
    public @NotNull String toString()
    {
      if (isValid())
        return "Location(line=" + line + ",pos=" + (charPositionInLine + 1) + ')';
      else
        return "Location(<invalid>)";
    }
  }




  /**
   * Strategy interface for formatting line numbers in error output.
   * <p>
   * Implementations control how line numbers are displayed in the formatted error messages. The {@code format}
   * method must always return a string of fixed length to ensure proper alignment of all output lines.
   *
   * @author Jeroen Gremmen
   * @since 0.5.2
   *
   * @see GenericSyntaxErrorFormatter#getLineNumberFormatter(int, int)
   */
  @FunctionalInterface
  public interface LineNumberFormatter
  {
    /**
     * Format the given {@code lineNumber}. This method must return a string of a fixed length, regardless of the
     * line number being formatted. 
     * <p>
     * Note: the highest line number must be known to create a suitable implementation.
     * 
     * @param lineNumber  line number to format ({@code 1}..{@code n})
     * @param markedLine  indicates whether the line contains an error marker
     * 
     * @return  the formatted line number, never {@code null}
     *
     * @see GenericSyntaxErrorFormatter#getLineNumberFormatter(int, int) 
     */
    @Contract(pure = true)
    @NotNull String format(@Range(from = 1, to = MAX_VALUE) int lineNumber, boolean markedLine);
  }




  /**
   * Default implementation of line number formatting with configurable padding and decorations.
   * <p>
   * This formatter produces line numbers with zero-padding (or other padding characters), optional prefix and suffix
   * strings. For example, it can format line numbers as "001: ", " 42: ", etc., with consistent width for proper
   * alignment.
   * <p>
   * This class is a helper for the syntax error formatting done by {@link GenericSyntaxErrorFormatter} and is not meant
   * to be used outside of it. The formatter creates a new instance, by means of
   * {@link GenericSyntaxErrorFormatter#getLineNumberFormatter(int, int) getLineNumberFormatter}, for each syntax error
   * it formats. Subclasses of the formatter can return a different implementation or a subclass of this class to change
   * how line numbers are formatted. The {@code protected} fields give such subclasses access to the configuration and
   * the output buffer.
   * <p>
   * Instances are not thread-safe: {@link #format(int, boolean) format} writes the line number into the shared
   * {@link #chars} buffer. An instance must therefore not be shared between threads.
   *
   * @author Jeroen Gremmen
   * @since 0.5.2
   */
  public static class DefaultLineNumberFormatter implements LineNumberFormatter
  {
    /** Length of the prefix at the start of {@link #chars}. */
    protected final int prefixLength;

    /**
     * Output buffer holding the prefix, the line number field and the suffix. {@link #format(int, boolean) format}
     * overwrites the line number field on each call.
     */
    protected final char[] chars;

    /** Width of the line number field in {@link #chars}, in digits. */
    protected final int lineNumberWidth;

    /** Character used to pad line numbers that have fewer digits than {@link #lineNumberWidth}. */
    protected final char paddingChar;


    /**
     * Creates a line number formatter with the specified configuration.
     * <p>
     * The formatter pads line numbers to a fixed width using the padding character, and optionally adds prefix and
     * suffix strings. A width of {@code 0} omits the line number, so that only the prefix and suffix are produced.
     *
     * @param lineNumberWidth  the width (number of digits) for the line number field, 0 to 10
     * @param paddingChar      the character to use for padding (typically '0' or ' ')
     * @param prefix           optional string to prepend before the line number, may be {@code null}
     * @param suffix           optional string to append after the line number, may be {@code null}
     *
     * @throws IllegalArgumentException  if {@code lineNumberWidth} is not in the range 0 to 10
     */
    public DefaultLineNumberFormatter(@Range(from = 0, to = 10) int lineNumberWidth, char paddingChar,
                                      String prefix, String suffix)
    {
      //noinspection ConstantValue
      if (lineNumberWidth < 0 || lineNumberWidth > 10)
        throw new IllegalArgumentException("line number width must be in the range 0..10: " + lineNumberWidth);

      this.lineNumberWidth = lineNumberWidth;
      this.paddingChar = paddingChar;

      var suffixLength = suffix == null ? 0 : suffix.length();

      prefixLength = prefix == null ? 0 : prefix.length();
      chars = new char[prefixLength + lineNumberWidth + suffixLength];

      if (prefixLength > 0)
        arraycopy(prefix.toCharArray(), 0, chars, 0, prefixLength);
      if (suffixLength > 0)
        arraycopy(suffix.toCharArray(), 0, chars, prefixLength + lineNumberWidth, suffixLength);
    }


    /**
     * Formats a line number with padding, prefix, and suffix.
     * <p>
     * The line number is padded to the configured width and combined with the prefix and suffix to produce a
     * fixed-length string. The {@code markedLine} parameter is not used by this default implementation but is
     * available for subclasses to override.
     *
     * @param lineNumber  the line number to format, must be positive
     * @param markedLine  {@code true} if this line contains an error marker (not used in default implementation)
     *
     * @return  the formatted line number with fixed length, never {@code null}
     *
     * @throws IllegalArgumentException  if {@code lineNumber} is not positive or, for a width other than {@code 0}, has
     *                                   more digits than the configured width
     */
    @Override
    public @NotNull String format(@Range(from = 1, to = MAX_VALUE) int lineNumber, boolean markedLine)
    {
      //noinspection ConstantValue
      if (lineNumber < 1)
        throw new IllegalArgumentException("line number must be positive: " + lineNumber);

      var remaining = lineNumber;

      for(var n = lineNumberWidth; n-- > 0; remaining /= 10)
      {
        chars[prefixLength + n] = n < lineNumberWidth - 1 && remaining == 0
            ? paddingChar
            : (char)((remaining % 10) + '0');
      }

      if (lineNumberWidth > 0 && remaining != 0)
      {
        throw new IllegalArgumentException("line number " + lineNumber + " has more than " + lineNumberWidth +
            " digit" + (lineNumberWidth == 1 ? "" : "s"));
      }

      return new String(chars);
    }
  }
}
