package ie.ul.TimeTable;

import ie.ul.WebInteraction.WebHelper;
import ie.ul.slot.EmptySlot;
import ie.ul.slot.LabratorySlot;
import ie.ul.slot.LectureSlot;
import ie.ul.slot.TutorialSlot;
import ie.ul.slot.iSlot;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Student timetable parsed from the UL timetable page. */
public final class TimeTable {

  /** Weekday columns in the parsed grid. */
  private static final int DAY_COUNT = 5;

  /** Hour rows in the parsed grid. */
  private static final int HOUR_COUNT = 9;

  /** First HTML column index that holds a weekday. */
  private static final int FIRST_DAY_COLUMN = 6;

  /** HTML column index one past the last weekday. */
  private static final int LAST_DAY_COLUMN = 11;

  /** Clock hour that maps to row zero. */
  private static final int FIRST_HOUR = 9;

  /** Distance from an uppercase ASCII letter to its lowercase form. */
  private static final int ASCII_CASE_GAP = 'a' - 'A';

  /** Module code, for example CS4012. */
  private static final Pattern MODULE_PATTERN =
      Pattern.compile("[A-Z]{2,3}[0-9]{3,4}", Pattern.CASE_INSENSITIVE);

  /** Room-shaped token used to decide whether a room was present. */
  private static final Pattern ROOM_PATTERN =
      Pattern.compile("[a-zA-Z]{1,2}[0-9]{2,3}", Pattern.CASE_INSENSITIVE);

  /** Clock time with two-digit hour and minute. */
  private static final Pattern TIMES = Pattern.compile("[0-9][0-9]:[0-9][0-9]");

  /** Student id this timetable was requested for. */
  private String studentID;

  /** Grid indexed by weekday, then by hour. */
  private iSlot[][] schedule;

  /** Last download error, when one occurred. */
  private String error;

  /** Whether the timetable download failed. */
  private boolean errorOccurred;

  /**
   * Downloads and parses the timetable for one student.
   *
   * @param id student id sent to the timetable site
   */
  public TimeTable(final String id) {
    this.schedule = new iSlot[DAY_COUNT][HOUR_COUNT];
    this.studentID = id;
    this.errorOccurred = false;

    WebHelper helper = new WebHelper();
    String html = helper.getStudentTimetable(this.studentID);
    if ("Error".equals(html)) {
      this.error = helper.getLastError();
      this.errorOccurred = true;
      return;
    }
    this.schedule = createTimeTable(html);
  }

  /**
   * Parsed grid, or null when the download failed.
   *
   * @return weekday-by-hour slots, or null after a download error
   */
  public iSlot[][] getTimeTable() {
    if (this.errorOccurred) {
      return null;
    }
    return this.schedule;
  }

  /**
   * Download error from the last failed request.
   *
   * @return the error text, or null when the download succeeded
   */
  public String getLastError() {
    return this.error;
  }

  /**
   * Builds a grid from timetable HTML.
   *
   * @param html timetable page markup
   * @return the grid, with null cells where no slot was parsed
   */
  private static iSlot[][] createTimeTable(final String html) {
    iSlot[][] parsed = new iSlot[DAY_COUNT][HOUR_COUNT];
    List<String> tables = elements(html, "table");
    if (tables.isEmpty()) {
      return parsed;
    }
    int columnCount = 0;
    for (String cell : elements(tables.get(0), "td")) {
      if (columnCount >= FIRST_DAY_COLUMN && columnCount < LAST_DAY_COLUMN) {
        for (String element : elements(cell, "p")) {
          add(parsed, columnCount, element);
        }
      }
      columnCount++;
    }
    return parsed;
  }

  /**
   * Writes one paragraph element into the grid.
   *
   * @param grid grid being filled
   * @param col HTML column index of the enclosing cell
   * @param s full paragraph element, including its tags
   */
  private static void add(final iSlot[][] grid, final int col, final String s) {
    String module = "";
    Matcher modules = MODULE_PATTERN.matcher(s);
    if (modules.find()) {
      module = modules.group();
    }

    String room = "";
    Matcher rooms = ROOM_PATTERN.matcher(s);
    if (rooms.find()) {
      room = modules.group();
    }

    int start = 0;
    int end = 0;
    Matcher times = TIMES.matcher(s);
    if (times.find()) {
      start = hourOf(times.group());
      times.find();
      end = hourOf(times.group());
    }
    placeSlot(grid, col, s, room, module, start, end);
  }

  /**
   * Places the slot, and the following hour when a typed slot runs long.
   *
   * @param parsed grid being filled
   * @param columnCount HTML column index of the enclosing cell
   * @param element full paragraph element
   * @param room room text stored on the slot
   * @param module module text stored on the slot
   * @param start start hour
   * @param end end hour
   */
  private static void placeSlot(
      final iSlot[][] parsed,
      final int columnCount,
      final String element,
      final String room,
      final String module,
      final int start,
      final int end) {
    place(parsed, columnCount, start, slot(element, room, module, start));
    if (end - start > 1 && typed(element)) {
      iSlot next = slot(element, room, module, start + 1);
      place(parsed, columnCount, start + 1, next);
    }
  }

  /**
   * Whether the whole element is exactly a lecture, tutorial, or lab marker.
   *
   * @param element full paragraph element
   * @return true when the element is a typed marker
   */
  private static boolean typed(final String element) {
    boolean lecture = "LEC".equals(element);
    boolean tutorial = "TUT".equals(element);
    boolean lab = "LAB".equals(element);
    return lecture || tutorial || lab;
  }

  /**
   * Slot instance for a paragraph element.
   *
   * @param kind full paragraph element
   * @param room room text
   * @param code module text
   * @param hour clock hour stored on the slot
   * @return the slot
   */
  private static iSlot slot(
      final String kind, final String room, final String code, final int hour) {
    if ("LEC".equals(kind)) {
      return new LectureSlot(room, code, hour);
    }
    if ("TUT".equals(kind)) {
      return new TutorialSlot(room, code, hour);
    }
    if ("LAB".equals(kind)) {
      return new LabratorySlot(room, code, hour);
    }
    return new EmptySlot();
  }

  /**
   * Stores a slot at the weekday and hour derived from the HTML indexes.
   *
   * @param grid grid being filled
   * @param col HTML column index
   * @param hour clock hour
   * @param entry slot to store
   */
  private static void place(
      final iSlot[][] grid, final int col, final int hour, final iSlot entry) {
    grid[col - FIRST_DAY_COLUMN][hour - FIRST_HOUR] = entry;
  }

  /**
   * Hour from a clock token, keeping a single stripped leading zero.
   *
   * @param clock HH:MM or a bare hour
   * @return the hour
   */
  private static int hourOf(final String clock) {
    String hour = clock;
    int colon = clock.indexOf(':');
    if (colon >= 0) {
      hour = clock.substring(0, colon);
      if (hour.startsWith("0")) {
        hour = hour.substring(1);
      }
    }
    return Integer.parseInt(hour);
  }

  /**
   * Non-overlapping elements for one tag, in document order.
   *
   * <p>A forward scan matches a reluctant tag pattern.
   *
   * <p>HTML cannot force polynomial backtracking.
   *
   * @param html source text
   * @param tag tag name, such as table
   * @return each element, including its tags
   */
  private static List<String> elements(final String html, final String tag) {
    String open = "<" + tag;
    String close = "</" + tag + ">";
    List<String> found = new ArrayList<String>();
    int from = 0;
    while (from < html.length()) {
      int openAt = indexOfIgnoreAsciiCase(html, open, from);
      if (openAt < 0) {
        break;
      }
      int tagEnd = html.indexOf('>', openAt + open.length());
      if (tagEnd < 0) {
        break;
      }
      int closeAt = indexOfIgnoreAsciiCase(html, close, tagEnd + 1);
      if (closeAt < 0) {
        break;
      }
      int end = closeAt + close.length();
      found.add(html.substring(openAt, end));
      from = end;
    }
    return found;
  }

  /**
   * Index of an ASCII case-insensitive match, or -1.
   *
   * @param text text to search
   * @param needle literal to find
   * @param from index to start at
   * @return the match index, or -1
   */
  private static int indexOfIgnoreAsciiCase(
      final String text, final String needle, final int from) {
    int start = from;
    if (start < 0) {
      start = 0;
    }
    int last = text.length() - needle.length();
    for (int index = start; index <= last; index++) {
      if (regionEqualsIgnoreAsciiCase(text, index, needle)) {
        return index;
      }
    }
    return -1;
  }

  /**
   * Whether the text at an offset equals the needle, ignoring ASCII case.
   *
   * @param text text to search
   * @param offset start index in the text
   * @param needle literal to compare
   * @return true when the region matches
   */
  private static boolean regionEqualsIgnoreAsciiCase(
      final String text, final int offset, final String needle) {
    for (int index = 0; index < needle.length(); index++) {
      char left = text.charAt(offset + index);
      char right = needle.charAt(index);
      if (left != right && asciiLower(left) != asciiLower(right)) {
        return false;
      }
    }
    return true;
  }

  /**
   * Lowercases an ASCII letter and leaves every other character unchanged.
   *
   * @param character character to fold
   * @return the folded character
   */
  private static char asciiLower(final char character) {
    if (character >= 'A' && character <= 'Z') {
      return (char) (character + ASCII_CASE_GAP);
    }
    return character;
  }
}
