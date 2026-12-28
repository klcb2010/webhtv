/*
 * Copyright (C) 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package androidx.media3.exoplayer.libass;

import androidx.annotation.Nullable;
import androidx.media3.common.util.UnstableApi;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Reads the metadata of font files, including the faces stored in a font collection.
 *
 * <p>Both standalone fonts (TrueType, OpenType and the Apple {@code true} flavour) and font
 * collections ({@code .ttc} and {@code .otc}) are supported. A collection is a sequence of
 * standalone font directories referenced by a {@code ttcf} header, each of which is exposed as a
 * separate {@link Face} that can be selected by index.
 */
@UnstableApi
public final class LibassFontFile {

  /**
   * A single face of a font file.
   *
   * <p>For standalone font files {@link #index} is {@code 0} and {@link #inCollection} is {@code
   * false}. For font collections the index is the position of the face in the collection, which can
   * be passed to {@code android.graphics.Typeface.Builder#setTtcIndex(int)}.
   */
  public static final class Face {

    /** The index of this face within its font file, starting from {@code 0}. */
    public final int index;

    /** Whether the face was read from a font collection rather than a standalone font file. */
    public final boolean inCollection;

    /** The family name of the face. */
    @Nullable public final String familyName;

    /** The style name of the face, or {@code null} if the font does not declare one. */
    @Nullable public final String styleName;

    public Face(
        int index, boolean inCollection, @Nullable String familyName, @Nullable String styleName) {
      this.index = index;
      this.inCollection = inCollection;
      this.familyName = familyName;
      this.styleName = styleName;
    }

    @Override
    public String toString() {
      return "Face{index="
          + index
          + ", inCollection="
          + inCollection
          + ", familyName="
          + familyName
          + ", styleName="
          + styleName
          + '}';
    }
  }

  private static final int SFNT_VERSION_TRUE_TYPE = 0x00010000;
  private static final int SFNT_VERSION_CFF = 0x4F54544F; // 'OTTO'
  private static final int SFNT_VERSION_APPLE_TRUE_TYPE = 0x74727565; // 'true'
  private static final int TAG_TTCF = 0x74746366; // 'ttcf'
  private static final int TAG_NAME = 0x6E616D65; // 'name'

  private static final int NAME_HEADER_BYTES = 6;
  private static final int NAME_RECORD_BYTES = 12;
  private static final int SFNT_HEADER_BYTES = 12;
  private static final int TABLE_RECORD_BYTES = 16;

  private static final int NAME_ID_FAMILY = 1;
  private static final int NAME_ID_SUBFAMILY = 2;
  private static final int NAME_ID_TYPOGRAPHIC_FAMILY = 16;
  private static final int NAME_ID_TYPOGRAPHIC_SUBFAMILY = 17;
  private static final int PLATFORM_UNICODE = 0;
  private static final int PLATFORM_MACINTOSH = 1;
  private static final int PLATFORM_WINDOWS = 3;
  private static final int LANGUAGE_ENGLISH_UNITED_STATES = 0x0409;

  /** Upper bound on the number of faces read from a single file. */
  private static final int MAX_FACES = 512;
  /** Upper bound on the number of records read from a single name table. */
  private static final int MAX_NAME_RECORDS = 1024;
  /** Upper bound on the size of a name table, to keep a malformed file from allocating freely. */
  private static final int MAX_NAME_TABLE_BYTES = 1 << 20;

  private static final int RANK_NONE = 0;
  private static final int RANK_MACINTOSH = 1;
  private static final int RANK_UNICODE = 2;
  private static final int RANK_WINDOWS = 3;
  private static final int RANK_WINDOWS_ENGLISH = 4;

  private LibassFontFile() {}

  /**
   * Returns the family name stored in the first face of the font file.
   *
   * @param file The font file.
   * @return The family name, or {@code null} if the file does not contain one.
   * @throws IOException If the file cannot be read.
   */
  @Nullable
  public static String getFamilyName(File file) throws IOException {
    List<Face> faces = listFaces(file);
    return faces.isEmpty() ? null : faces.get(0).familyName;
  }

  /**
   * Lists the faces stored in the font file.
   *
   * <p>Faces that cannot be read, and faces without a family name, are skipped, so the returned
   * indexes are not necessarily contiguous. The returned list is unmodifiable.
   *
   * @param file The font file, either standalone or a collection.
   * @return The faces of the font file, or an empty list if the file is not a supported font.
   * @throws IOException If the file cannot be read or its header is malformed.
   */
  public static List<Face> listFaces(File file) throws IOException {
    long fileLength = file.length();
    if (fileLength < SFNT_HEADER_BYTES) {
      throw new IOException("Font file is too small: " + fileLength + " bytes");
    }
    try (RandomAccessFile input = new RandomAccessFile(file, "r")) {
      Headers headers = readHeaders(input, fileLength);
      List<Face> faces = new ArrayList<>(headers.offsets.size());
      for (int i = 0; i < headers.offsets.size(); i++) {
        Names names = readFaceNames(input, headers.offsets.get(i), fileLength);
        if (names == null || names.familyName == null) {
          continue;
        }
        faces.add(new Face(i, headers.inCollection, names.familyName, names.styleName));
      }
      return Collections.unmodifiableList(faces);
    }
  }

  /**
   * Returns the font directories declared by the file header.
   *
   * @return One offset for a standalone font, one per face for a collection, or an empty list if
   *     the file is not a supported font.
   */
  private static Headers readHeaders(RandomAccessFile input, long fileLength) throws IOException {
    int tag = input.readInt();
    if (tag == TAG_TTCF) {
      input.readUnsignedShort(); // majorVersion
      input.readUnsignedShort(); // minorVersion
      long numFonts = input.readInt() & 0xFFFFFFFFL;
      if (numFonts == 0) {
        return Headers.EMPTY;
      }
      if (numFonts > MAX_FACES) {
        throw new IOException("Font collection declares too many faces: " + numFonts);
      }
      if (SFNT_HEADER_BYTES + numFonts * 4 > fileLength) {
        throw new IOException("Truncated font collection header");
      }
      List<Long> offsets = new ArrayList<>((int) numFonts);
      for (int i = 0; i < numFonts; i++) {
        offsets.add(input.readInt() & 0xFFFFFFFFL);
      }
      return new Headers(offsets, true);
    }
    if (isSfntVersion(tag)) {
      return new Headers(Collections.singletonList(0L), false);
    }
    return Headers.EMPTY;
  }

  private static boolean isSfntVersion(int version) {
    return version == SFNT_VERSION_TRUE_TYPE
        || version == SFNT_VERSION_CFF
        || version == SFNT_VERSION_APPLE_TRUE_TYPE;
  }

  /**
   * Reads the family and style names of the face whose table directory starts at the given offset.
   *
   * @return The names, or {@code null} if the face cannot be read.
   */
  @Nullable
  private static Names readFaceNames(RandomAccessFile input, long directoryOffset, long fileLength)
      throws IOException {
    if (directoryOffset < 0 || directoryOffset + SFNT_HEADER_BYTES > fileLength) {
      return null;
    }
    input.seek(directoryOffset);
    if (!isSfntVersion(input.readInt())) {
      return null;
    }
    int numTables = input.readUnsignedShort();
    input.skipBytes(6); // searchRange, entrySelector, rangeShift
    long recordsEnd =
        directoryOffset + SFNT_HEADER_BYTES + (long) numTables * TABLE_RECORD_BYTES;
    if (numTables <= 0 || recordsEnd > fileLength) {
      return null;
    }
    long nameTableOffset = -1;
    long nameTableLength = 0;
    for (int i = 0; i < numTables; i++) {
      int tag = input.readInt();
      input.readInt(); // checksum
      long offset = input.readInt() & 0xFFFFFFFFL;
      long length = input.readInt() & 0xFFFFFFFFL;
      if (tag == TAG_NAME) {
        nameTableOffset = offset;
        nameTableLength = length;
        break;
      }
    }
    if (nameTableOffset < 0
        || nameTableLength < NAME_HEADER_BYTES
        || nameTableLength > MAX_NAME_TABLE_BYTES
        || nameTableOffset + nameTableLength > fileLength) {
      return null;
    }
    byte[] nameTable = new byte[(int) nameTableLength];
    input.seek(nameTableOffset);
    input.readFully(nameTable);
    return parseNameTable(nameTable);
  }

  /** Parses a {@code name} table and picks the best family and style names it contains. */
  private static Names parseNameTable(byte[] table) {
    if (table.length < NAME_HEADER_BYTES) {
      return new Names(null, null);
    }
    int count = readUnsignedShort(table, 2);
    int stringOffset = readUnsignedShort(table, 4);
    Name candidateFamily = new Name();
    Name candidateFamilyTypographic = new Name();
    Name candidateStyle = new Name();
    Name candidateStyleTypographic = new Name();
    for (int i = 0; i < Math.min(count, MAX_NAME_RECORDS); i++) {
      int recordOffset = NAME_HEADER_BYTES + i * NAME_RECORD_BYTES;
      if (recordOffset + NAME_RECORD_BYTES > table.length) {
        break;
      }
      int platformId = readUnsignedShort(table, recordOffset);
      int encodingId = readUnsignedShort(table, recordOffset + 2);
      int languageId = readUnsignedShort(table, recordOffset + 4);
      int nameId = readUnsignedShort(table, recordOffset + 6);
      int length = readUnsignedShort(table, recordOffset + 8);
      int offset = readUnsignedShort(table, recordOffset + 10);
      if (nameId != NAME_ID_FAMILY
          && nameId != NAME_ID_SUBFAMILY
          && nameId != NAME_ID_TYPOGRAPHIC_FAMILY
          && nameId != NAME_ID_TYPOGRAPHIC_SUBFAMILY) {
        continue;
      }
      int rank = getPlatformRank(platformId, encodingId, languageId);
      if (rank == RANK_NONE || length <= 0) {
        continue;
      }
      long start = (long) stringOffset + offset;
      if (start + length > table.length) {
        continue;
      }
      String value = decode(table, (int) start, length, platformId);
      if (value == null || value.isEmpty()) {
        continue;
      }
      boolean typographic =
          nameId == NAME_ID_TYPOGRAPHIC_FAMILY || nameId == NAME_ID_TYPOGRAPHIC_SUBFAMILY;
      boolean family = nameId == NAME_ID_FAMILY || nameId == NAME_ID_TYPOGRAPHIC_FAMILY;
      if (family) {
        if (typographic) {
          candidateFamilyTypographic.accept(rank, value);
        } else {
          candidateFamily.accept(rank, value);
        }
      } else {
        if (typographic) {
          candidateStyleTypographic.accept(rank, value);
        } else {
          candidateStyle.accept(rank, value);
        }
      }
    }
    String familyName = candidateFamilyTypographic.value != null
        ? candidateFamilyTypographic.value
        : candidateFamily.value;
    String styleName = candidateStyleTypographic.value != null
        ? candidateStyleTypographic.value
        : candidateStyle.value;
    return new Names(familyName, styleName);
  }

  /**
   * Returns the preference of a name record, higher being better.
   *
   * <p>Windows records are preferred over Unicode and Macintosh ones because they cover the widest
   * range of names, and the English (United States) language of the Windows platform is preferred
   * so that the same face is named consistently across locales.
   */
  private static int getPlatformRank(int platformId, int encodingId, int languageId) {
    if (platformId == PLATFORM_WINDOWS && (encodingId == 0 || encodingId == 1)) {
      return languageId == LANGUAGE_ENGLISH_UNITED_STATES ? RANK_WINDOWS_ENGLISH : RANK_WINDOWS;
    }
    if (platformId == PLATFORM_UNICODE) {
      return RANK_UNICODE;
    }
    if (platformId == PLATFORM_MACINTOSH && encodingId == 0) {
      return RANK_MACINTOSH;
    }
    return RANK_NONE;
  }

  @Nullable
  private static String decode(byte[] table, int offset, int length, int platformId) {
    String value = platformId == PLATFORM_MACINTOSH
        ? new String(table, offset, length, StandardCharsets.ISO_8859_1)
        : new String(table, offset, length, StandardCharsets.UTF_16BE);
    int end = value.length();
    while (end > 0 && value.charAt(end - 1) == '\0') {
      end--;
    }
    return value.substring(0, end);
  }

  private static int readUnsignedShort(byte[] data, int offset) {
    return ((data[offset] & 0xFF) << 8) | (data[offset + 1] & 0xFF);
  }

  /** The font directories declared by a file header. */
  private static final class Headers {

    private static final Headers EMPTY = new Headers(Collections.emptyList(), false);

    private final List<Long> offsets;
    private final boolean inCollection;

    private Headers(List<Long> offsets, boolean inCollection) {
      this.offsets = offsets;
      this.inCollection = inCollection;
    }
  }

  /** A name record candidate; a higher rank replaces the current value. */
  private static final class Name {
    @Nullable private String value;
    private int rank = RANK_NONE;

    private void accept(int newRank, String newValue) {
      if (newRank >= rank) {
        rank = newRank;
        value = newValue;
      }
    }
  }

  private static final class Names {
    @Nullable private final String familyName;
    @Nullable private final String styleName;

    private Names(@Nullable String familyName, @Nullable String styleName) {
      this.familyName = familyName;
      this.styleName = styleName;
    }
  }
}
