package org.openfitnessframework.off.core.json.internal;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.SourcePosition;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.json.JsonArray;
import org.openfitnessframework.off.core.json.JsonBoolean;
import org.openfitnessframework.off.core.json.JsonLimits;
import org.openfitnessframework.off.core.json.JsonNull;
import org.openfitnessframework.off.core.json.JsonNumber;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonPointer;
import org.openfitnessframework.off.core.json.JsonString;
import org.openfitnessframework.off.core.json.JsonValue;

/**
 * One-pass strict JSON reader (OFF 0.3 §4.1, RFC 8259). Not thread-safe; create one per document.
 *
 * <p>Decodes UTF-8 itself, keeps its own stack of open containers (no recursion), stops at the
 * first syntax, encoding or limit error and collects duplicate member names.
 */
public final class StrictJsonReader {

  private final byte[] in;
  private final JsonLimits limits;
  private int pos;
  private int line = 1;
  private int lineStart;
  private int columnLineStart = -1;
  private int columnOffset;
  private int column;
  private final List<Violation> duplicates = new ArrayList<>();
  private final ArrayList<Frame> stack = new ArrayList<>();

  /**
   * Creates a reader for one document.
   *
   * @param in the document bytes; not modified
   * @param limits the limits to enforce
   */
  public StrictJsonReader(byte[] in, JsonLimits limits) {
    this.in = in;
    this.limits = limits;
  }

  /**
   * Reads the document.
   *
   * @return the JSON tree, or the single hard error, or all duplicate members
   */
  public Validation<JsonValue> read() {
    if (in.length > limits.maxDocumentBytes()) {
      return Validation.invalid(
          new Violation(
              ViolationCode.RESOURCE_LIMIT,
              "",
              "document has "
                  + in.length
                  + " bytes, more than the limit maxDocumentBytes = "
                  + limits.maxDocumentBytes()));
    }
    try {
      checkEncodingPrefix();
      JsonValue value = readDocument();
      return duplicates.isEmpty() ? Validation.valid(value) : Validation.invalid(duplicates);
    } catch (Stop stop) {
      return Validation.invalid(stop.violation);
    }
  }

  private void checkEncodingPrefix() {
    int n = in.length;
    if (n >= 3 && b(0) == 0xEF && b(1) == 0xBB && b(2) == 0xBF) {
      throw encoding("UTF-8 byte order mark is not allowed", 0);
    }
    if (n >= 2 && ((b(0) == 0xFE && b(1) == 0xFF) || (b(0) == 0xFF && b(1) == 0xFE))) {
      throw encoding("UTF-16/UTF-32 byte order mark: the document must be UTF-8", 0);
    }
    if (n >= 2 && (b(0) == 0 || b(1) == 0)) {
      throw encoding("NUL byte at the start: UTF-16/UTF-32 input, the document must be UTF-8", 0);
    }
  }

  private JsonValue readDocument() {
    skipWhitespace();
    while (true) {
      JsonValue value;
      if (pos >= in.length) {
        throw unexpected("expected a JSON value");
      }
      int c = b(pos);
      if (c == '{') {
        open(true);
        pos++;
        skipWhitespace();
        if (pos < in.length && b(pos) == '}') {
          pos++;
          value = close();
        } else {
          readMemberName(top());
          continue;
        }
      } else if (c == '[') {
        open(false);
        pos++;
        skipWhitespace();
        if (pos < in.length && b(pos) == ']') {
          pos++;
          value = close();
        } else {
          startElement(top());
          continue;
        }
      } else {
        value = readScalar();
      }
      while (true) {
        if (stack.isEmpty()) {
          skipWhitespace();
          if (pos < in.length) {
            throw unexpected("after the top-level value");
          }
          return value;
        }
        Frame frame = top();
        frame.add(value);
        skipWhitespace();
        char close = frame.object ? '}' : ']';
        if (pos >= in.length) {
          throw syntax("unexpected end of input: expected ',' or '" + close + "'", pos);
        }
        c = b(pos);
        if (c == ',') {
          pos++;
          skipWhitespace();
          if (frame.object) {
            readMemberName(frame);
          } else {
            startElement(frame);
          }
          break;
        } else if (c == close) {
          pos++;
          value = close();
        } else {
          throw unexpected("expected ',' or '" + close + "'");
        }
      }
    }
  }

  private void open(boolean object) {
    if (stack.size() >= limits.maxDepth()) {
      throw limit(
          "nesting deeper than the limit maxDepth = " + limits.maxDepth(), pos, currentPointer());
    }
    stack.add(new Frame(object));
  }

  private JsonValue close() {
    Frame frame = stack.remove(stack.size() - 1);
    return frame.object ? new JsonObject(frame.members) : new JsonArray(frame.elements);
  }

  private Frame top() {
    return stack.get(stack.size() - 1);
  }

  /** Pointer of the value being read: the open containers plus the current child, if any. */
  private String currentPointer() {
    return pointer(stack.size());
  }

  /** Pointer of the innermost open container. */
  private String containerPointer() {
    return pointer(stack.size() - 1);
  }

  /**
   * Builds a pointer from the child tokens of the first {@code frames} frames. Pointers are built
   * only when needed, so deep nesting costs linear memory.
   */
  private String pointer(int frames) {
    StringBuilder sb = new StringBuilder();
    for (int i = 0; i < frames; i++) {
      String token = stack.get(i).childToken;
      if (token != null) {
        sb.append('/').append(token);
      }
    }
    return sb.toString();
  }

  private void startElement(Frame frame) {
    if (frame.count >= limits.maxArrayElements()) {
      throw limit(
          "array has more elements than the limit maxArrayElements = " + limits.maxArrayElements(),
          pos,
          containerPointer());
    }
    frame.childToken = Integer.toString(frame.count);
    frame.count++;
  }

  private void readMemberName(Frame frame) {
    if (pos >= in.length || b(pos) != '"') {
      throw unexpected("expected a member name in double quotes");
    }
    if (frame.count >= limits.maxObjectMembers()) {
      throw limit(
          "object has more members than the limit maxObjectMembers = " + limits.maxObjectMembers(),
          pos,
          containerPointer());
    }
    int nameStart = pos;
    frame.childToken = null;
    String name = readString();
    String pointer = JsonPointer.append(containerPointer(), name);
    if (frame.members.containsKey(name)) {
      duplicates.add(
          new Violation(
              ViolationCode.DUPLICATE_MEMBER,
              pointer,
              "duplicate member name \"" + name + "\"",
              position(nameStart)));
    }
    skipWhitespace();
    if (pos >= in.length || b(pos) != ':') {
      throw unexpected("expected ':' after the member name");
    }
    pos++;
    skipWhitespace();
    frame.pendingName = name;
    frame.childToken = JsonPointer.escape(name);
    frame.count++;
  }

  private JsonValue readScalar() {
    int c = b(pos);
    if (c == '"') {
      return new JsonString(readString());
    }
    if (c == '-' || isDigit(c)) {
      return readNumber();
    }
    if (c == 't') {
      readLiteral("true");
      return JsonBoolean.TRUE;
    }
    if (c == 'f') {
      readLiteral("false");
      return JsonBoolean.FALSE;
    }
    if (c == 'n') {
      readLiteral("null");
      return JsonNull.INSTANCE;
    }
    throw unexpected("expected a JSON value");
  }

  private void readLiteral(String literal) {
    int start = pos;
    for (int i = 0; i < literal.length(); i++) {
      if (pos >= in.length || b(pos) != literal.charAt(i)) {
        throw syntax("invalid literal: expected " + literal, start);
      }
      pos++;
    }
  }

  private JsonValue readNumber() {
    int start = pos;
    if (b(pos) == '-') {
      numberChar(start);
    }
    if (pos >= in.length || !isDigit(b(pos))) {
      throw unexpected("expected a digit in the number");
    }
    if (b(pos) == '0') {
      numberChar(start);
      if (pos < in.length && isDigit(b(pos))) {
        throw syntax("leading zeros are not allowed in numbers", pos);
      }
    } else {
      digits(start);
    }
    if (pos < in.length && b(pos) == '.') {
      numberChar(start);
      requireDigit();
      digits(start);
    }
    if (pos < in.length && (b(pos) == 'e' || b(pos) == 'E')) {
      numberChar(start);
      if (pos < in.length && (b(pos) == '+' || b(pos) == '-')) {
        numberChar(start);
      }
      requireDigit();
      digits(start);
    }
    return new JsonNumber(
        new String(in, start, pos - start, java.nio.charset.StandardCharsets.US_ASCII));
  }

  private void requireDigit() {
    if (pos >= in.length || !isDigit(b(pos))) {
      throw unexpected("expected a digit in the number");
    }
  }

  private void digits(int start) {
    while (pos < in.length && isDigit(b(pos))) {
      numberChar(start);
    }
  }

  private void numberChar(int start) {
    if (pos - start >= limits.maxNumberLength()) {
      throw limit(
          "number literal longer than the limit maxNumberLength = " + limits.maxNumberLength(),
          pos,
          currentPointer());
    }
    pos++;
  }

  /** Reads a string starting at the opening quote and returns its unescaped value. */
  private String readString() {
    int start = pos;
    pos++;
    StringBuilder sb = new StringBuilder();
    long utf8Length = 0;
    while (true) {
      if (pos >= in.length) {
        throw syntax("unterminated string", start);
      }
      int charStart = pos;
      int c = b(pos);
      int cp;
      if (c == '"') {
        pos++;
        return sb.toString();
      } else if (c == '\\') {
        cp = readEscape();
      } else if (c < 0x20) {
        throw syntax("unescaped control character " + codePoint(c) + " in string", pos);
      } else if (c < 0x80) {
        cp = c;
        pos++;
      } else {
        cp = decodeUtf8();
      }
      utf8Length += utf8Length(cp);
      if (utf8Length > limits.maxStringBytes()) {
        throw limit(
            "string longer than the limit maxStringBytes = " + limits.maxStringBytes(),
            charStart,
            currentPointer());
      }
      sb.appendCodePoint(cp);
    }
  }

  private int readEscape() {
    int start = pos;
    pos++;
    if (pos >= in.length) {
      throw syntax("unterminated string", start);
    }
    int c = b(pos);
    pos++;
    return switch (c) {
      case '"', '\\', '/' -> c;
      case 'b' -> '\b';
      case 'f' -> '\f';
      case 'n' -> '\n';
      case 'r' -> '\r';
      case 't' -> '\t';
      case 'u' -> readUnicodeEscape(start);
      default -> throw syntax("invalid escape sequence in string", start);
    };
  }

  private int readUnicodeEscape(int start) {
    int unit = readHex4(start);
    if (Character.isLowSurrogate((char) unit)) {
      throw encoding("escaped lone low surrogate " + codePoint(unit), start);
    }
    if (!Character.isHighSurrogate((char) unit)) {
      return unit;
    }
    if (pos + 1 < in.length && b(pos) == '\\' && b(pos + 1) == 'u') {
      int secondStart = pos;
      pos += 2;
      int low = readHex4(secondStart);
      if (Character.isLowSurrogate((char) low)) {
        return Character.toCodePoint((char) unit, (char) low);
      }
    }
    throw encoding(
        "escaped high surrogate " + codePoint(unit) + " not followed by a low surrogate", start);
  }

  private int readHex4(int escapeStart) {
    int value = 0;
    for (int i = 0; i < 4; i++) {
      int digit = pos < in.length ? hexDigit(b(pos)) : -1;
      if (digit < 0) {
        throw syntax("invalid \\u escape: expected four hex digits", escapeStart);
      }
      value = value * 16 + digit;
      pos++;
    }
    return value;
  }

  /** Decodes one non-ASCII UTF-8 sequence at {@code pos} and advances past it. */
  private int decodeUtf8() {
    int start = pos;
    int b0 = b(start);
    int need;
    int cp;
    int lower = 0x80;
    int upper = 0xBF;
    if (b0 >= 0xC2 && b0 <= 0xDF) {
      need = 1;
      cp = b0 & 0x1F;
    } else if (b0 >= 0xE0 && b0 <= 0xEF) {
      need = 2;
      cp = b0 & 0x0F;
      if (b0 == 0xE0) {
        lower = 0xA0;
      } else if (b0 == 0xED) {
        upper = 0x9F;
      }
    } else if (b0 >= 0xF0 && b0 <= 0xF4) {
      need = 3;
      cp = b0 & 0x07;
      if (b0 == 0xF0) {
        lower = 0x90;
      } else if (b0 == 0xF4) {
        upper = 0x8F;
      }
    } else if (b0 <= 0xBF) {
      throw encoding("invalid UTF-8: unexpected continuation byte " + hexByte(b0), start);
    } else if (b0 <= 0xC1) {
      throw encoding("invalid UTF-8: overlong encoding (byte " + hexByte(b0) + ")", start);
    } else {
      throw encoding("invalid UTF-8: byte " + hexByte(b0) + " (above U+10FFFF)", start);
    }
    for (int i = 1; i <= need; i++) {
      if (start + i >= in.length) {
        throw encoding("invalid UTF-8: truncated sequence", start);
      }
      int bi = b(start + i);
      int lo = i == 1 ? lower : 0x80;
      int hi = i == 1 ? upper : 0xBF;
      if (bi < lo || bi > hi) {
        throw encoding("invalid UTF-8: " + utf8Problem(b0, bi, i), start);
      }
      cp = (cp << 6) | (bi & 0x3F);
    }
    pos = start + need + 1;
    return cp;
  }

  private static String utf8Problem(int b0, int bi, int index) {
    if (index == 1 && bi >= 0x80 && bi <= 0xBF) {
      if (b0 == 0xED) {
        return "encoded surrogate";
      }
      if (b0 == 0xF4) {
        return "code point above U+10FFFF";
      }
      return "overlong encoding";
    }
    return "truncated sequence or invalid continuation byte " + hexByte(bi);
  }

  private void skipWhitespace() {
    while (pos < in.length) {
      int c = b(pos);
      if (c == ' ' || c == '\t' || c == '\r') {
        pos++;
      } else if (c == '\n') {
        pos++;
        line++;
        lineStart = pos;
      } else {
        return;
      }
    }
  }

  private int b(int index) {
    return in[index] & 0xFF;
  }

  private static boolean isDigit(int c) {
    return c >= '0' && c <= '9';
  }

  private static int hexDigit(int c) {
    if (isDigit(c)) {
      return c - '0';
    }
    if (c >= 'a' && c <= 'f') {
      return c - 'a' + 10;
    }
    return c >= 'A' && c <= 'F' ? c - 'A' + 10 : -1;
  }

  private static int utf8Length(int cp) {
    if (cp < 0x80) {
      return 1;
    }
    if (cp < 0x800) {
      return 2;
    }
    return cp < 0x10000 ? 3 : 4;
  }

  /** Reports the character at {@code pos}, telling encoding errors apart from syntax errors. */
  private Stop unexpected(String expectation) {
    if (pos >= in.length) {
      return syntax("unexpected end of input: " + expectation, pos);
    }
    int c = b(pos);
    String found;
    if (c >= 0x80) {
      int start = pos;
      found = codePoint(decodeUtf8());
      pos = start;
    } else if (c >= 0x20 && c < 0x7F) {
      found = "'" + (char) c + "'";
    } else {
      found = codePoint(c);
    }
    return syntax("unexpected character " + found + ": " + expectation, pos);
  }

  private Stop syntax(String message, int offset) {
    return stop(ViolationCode.JSON_SYNTAX, message, offset, currentPointer());
  }

  private Stop encoding(String message, int offset) {
    return stop(ViolationCode.INVALID_ENCODING, message, offset, currentPointer());
  }

  private Stop limit(String message, int offset, String pointer) {
    return stop(ViolationCode.RESOURCE_LIMIT, message, offset, pointer);
  }

  private Stop stop(ViolationCode code, String message, int offset, String pointer) {
    SourcePosition position = position(offset);
    return new Stop(new Violation(code, pointer, message + " at " + position, position));
  }

  /**
   * Computes the position of an offset on the current line. Positions are requested in increasing
   * order, so the column is counted on from the last request: linear time in total.
   */
  private SourcePosition position(int offset) {
    if (columnLineStart != lineStart || offset < columnOffset) {
      columnLineStart = lineStart;
      columnOffset = lineStart;
      column = 1;
    }
    for (int i = columnOffset; i < offset; i++) {
      if ((in[i] & 0xC0) != 0x80) {
        column++;
      }
    }
    columnOffset = offset;
    return new SourcePosition(offset, line, column);
  }

  private static String codePoint(int cp) {
    String hex = Integer.toHexString(cp).toUpperCase(Locale.ROOT);
    return "U+" + "0000".substring(Math.min(4, hex.length())) + hex;
  }

  private static String hexByte(int b) {
    String hex = Integer.toHexString(b).toUpperCase(Locale.ROOT);
    return "0x" + (hex.length() == 1 ? "0" : "") + hex;
  }

  /** An open object or array. */
  private static final class Frame {
    final boolean object;
    final LinkedHashMap<String, JsonValue> members = new LinkedHashMap<>();
    final List<JsonValue> elements = new ArrayList<>();
    @Nullable String pendingName;
    @Nullable String childToken;
    int count;

    Frame(boolean object) {
      this.object = object;
    }

    void add(JsonValue value) {
      if (object) {
        String name = pendingName;
        if (name == null) {
          throw new IllegalStateException("no pending member name");
        }
        members.putIfAbsent(name, value);
        pendingName = null;
      } else {
        elements.add(value);
      }
      childToken = null;
    }
  }

  /** Ends reading at the first hard error. Never leaves this class. */
  private static final class Stop extends RuntimeException {
    private static final long serialVersionUID = 1L;

    @SuppressWarnings("serial")
    final transient Violation violation;

    Stop(Violation violation) {
      super(violation.message(), null, false, false);
      this.violation = violation;
    }
  }
}
