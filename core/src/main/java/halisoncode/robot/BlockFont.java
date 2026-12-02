package halisoncode.robot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The letters blocks.print writes (issue #512): our own font, 7 blocks high, most letters 5 wide, with one empty
 * column between letters. Lowercase is written as uppercase, and a character with no letter here as a question mark.
 * Plain Java so it is unit-testable without Minecraft.
 */
public final class BlockFont {
    /** Rows from the top; every row of a letter has the same width. */
    public static final int HEIGHT = 7;
    private static final Map<Character, String[]> GLYPHS = new HashMap<>();

    static {
        glyph('A', " ### ", "#   #", "#   #", "#####", "#   #", "#   #", "#   #");
        glyph('B', "#### ", "#   #", "#   #", "#### ", "#   #", "#   #", "#### ");
        glyph('C', " ### ", "#   #", "#    ", "#    ", "#    ", "#   #", " ### ");
        glyph('D', "#### ", "#   #", "#   #", "#   #", "#   #", "#   #", "#### ");
        glyph('E', "#####", "#    ", "#    ", "#### ", "#    ", "#    ", "#####");
        glyph('F', "#####", "#    ", "#    ", "#### ", "#    ", "#    ", "#    ");
        glyph('G', " ### ", "#   #", "#    ", "# ###", "#   #", "#   #", " ####");
        glyph('H', "#   #", "#   #", "#   #", "#####", "#   #", "#   #", "#   #");
        glyph('I', "###", " # ", " # ", " # ", " # ", " # ", "###");
        glyph('J', "  ###", "   # ", "   # ", "   # ", "   # ", "#  # ", " ##  ");
        glyph('K', "#   #", "#  # ", "# #  ", "##   ", "# #  ", "#  # ", "#   #");
        glyph('L', "#    ", "#    ", "#    ", "#    ", "#    ", "#    ", "#####");
        glyph('M', "#   #", "## ##", "# # #", "# # #", "#   #", "#   #", "#   #");
        glyph('N', "#   #", "#   #", "##  #", "# # #", "#  ##", "#   #", "#   #");
        glyph('O', " ### ", "#   #", "#   #", "#   #", "#   #", "#   #", " ### ");
        glyph('P', "#### ", "#   #", "#   #", "#### ", "#    ", "#    ", "#    ");
        glyph('Q', " ### ", "#   #", "#   #", "#   #", "# # #", "#  # ", " ## #");
        glyph('R', "#### ", "#   #", "#   #", "#### ", "# #  ", "#  # ", "#   #");
        glyph('S', " ####", "#    ", "#    ", " ### ", "    #", "    #", "#### ");
        glyph('T', "#####", "  #  ", "  #  ", "  #  ", "  #  ", "  #  ", "  #  ");
        glyph('U', "#   #", "#   #", "#   #", "#   #", "#   #", "#   #", " ### ");
        glyph('V', "#   #", "#   #", "#   #", "#   #", "#   #", " # # ", "  #  ");
        glyph('W', "#   #", "#   #", "#   #", "# # #", "# # #", "# # #", " # # ");
        glyph('X', "#   #", "#   #", " # # ", "  #  ", " # # ", "#   #", "#   #");
        glyph('Y', "#   #", "#   #", " # # ", "  #  ", "  #  ", "  #  ", "  #  ");
        glyph('Z', "#####", "    #", "   # ", "  #  ", " #   ", "#    ", "#####");
        glyph('Æ', " ####", "# #  ", "# #  ", "#####", "# #  ", "# #  ", "# ###");
        glyph('Ø', " ### ", "#  ##", "# # #", "# # #", "# # #", "##  #", " ### ");
        glyph('Å', "  #  ", " # # ", " ### ", "#   #", "#####", "#   #", "#   #");
        glyph('0', " ### ", "#   #", "#  ##", "# # #", "##  #", "#   #", " ### ");
        glyph('1', " # ", "## ", " # ", " # ", " # ", " # ", "###");
        glyph('2', " ### ", "#   #", "    #", "   # ", "  #  ", " #   ", "#####");
        glyph('3', "#####", "   # ", "  #  ", "   # ", "    #", "#   #", " ### ");
        glyph('4', "   # ", "  ## ", " # # ", "#  # ", "#####", "   # ", "   # ");
        glyph('5', "#####", "#    ", "#### ", "    #", "    #", "#   #", " ### ");
        glyph('6', "  ## ", " #   ", "#    ", "#### ", "#   #", "#   #", " ### ");
        glyph('7', "#####", "    #", "   # ", "  #  ", " #   ", " #   ", " #   ");
        glyph('8', " ### ", "#   #", "#   #", " ### ", "#   #", "#   #", " ### ");
        glyph('9', " ### ", "#   #", "#   #", " ####", "    #", "   # ", " ##  ");
        glyph(' ', "   ", "   ", "   ", "   ", "   ", "   ", "   ");
        glyph('.', " ", " ", " ", " ", " ", " ", "#");
        glyph(',', "  ", "  ", "  ", "  ", "  ", " #", "# ");
        glyph('!', "#", "#", "#", "#", "#", " ", "#");
        glyph('?', " ### ", "#   #", "    #", "   # ", "  #  ", "     ", "  #  ");
        glyph(':', " ", "#", " ", " ", " ", "#", " ");
        glyph('\'', "#", "#", " ", " ", " ", " ", " ");
        glyph('-', "   ", "   ", "   ", "###", "   ", "   ", "   ");
        glyph('+', "     ", "  #  ", "  #  ", "#####", "  #  ", "  #  ", "     ");
        glyph('=', "     ", "     ", "#####", "     ", "#####", "     ", "     ");
        glyph('/', "    #", "    #", "   # ", "  #  ", " #   ", "#    ", "#    ");
        glyph('(', "  #", " # ", "#  ", "#  ", "#  ", " # ", "  #");
        glyph(')', "#  ", " # ", "  #", "  #", "  #", " # ", "#  ");
    }

    private BlockFont() {
    }

    private static void glyph(char c, String... rows) {
        if (rows.length != HEIGHT) throw new IllegalArgumentException("glyph " + c + " has " + rows.length + " rows");
        for (String row : rows) if (row.length() != rows[0].length()) throw new IllegalArgumentException("glyph " + c + " has rows of different widths");
        GLYPHS.put(c, rows);
    }

    private static String[] glyph(char c) {
        String[] rows = GLYPHS.get(Character.toUpperCase(c));
        return rows != null ? rows : GLYPHS.get('?');
    }

    /** How many blocks long the text is along its direction, the gaps between letters included. */
    public static int width(String text) {
        int width = 0;
        for (int i = 0; i < text.length(); i++) width += glyph(text.charAt(i))[0].length() + (i == 0 ? 0 : 1);
        return width;
    }

    /** Every block of the text as {@code {along, up}}: along from 0 at the start of the first letter, up from 0 at the bottom row. */
    public static List<int[]> cells(String text) {
        List<int[]> cells = new ArrayList<>();
        int start = 0;
        for (int i = 0; i < text.length(); i++) {
            String[] rows = glyph(text.charAt(i));
            for (int row = 0; row < HEIGHT; row++) {
                for (int col = 0; col < rows[row].length(); col++) {
                    if (rows[row].charAt(col) == '#') cells.add(new int[]{start + col, HEIGHT - 1 - row});
                }
            }
            start += rows[0].length() + 1;
        }
        return cells;
    }
}
