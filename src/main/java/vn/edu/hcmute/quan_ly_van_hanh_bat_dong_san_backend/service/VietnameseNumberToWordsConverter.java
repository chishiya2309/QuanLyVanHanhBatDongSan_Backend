package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.service;

import java.math.BigDecimal;

/**
 * Utility to convert numeric amounts into Vietnamese text words.
 * Example: 4,500,000 -> "Bốn triệu năm trăm nghìn đồng"
 */
public final class VietnameseNumberToWordsConverter {

    private static final String[] DIGITS = {
            "không", "một", "hai", "ba", "bốn", "năm", "sáu", "bảy", "tám", "chín"
    };

    private static final String[] UNITS = {
            "", "nghìn", "triệu", "tỷ", "nghìn tỷ", "triệu tỷ"
    };

    private VietnameseNumberToWordsConverter() {}

    public static String convert(BigDecimal amount) {
        if (amount == null) {
            return "Không đồng";
        }
        return convert(amount.longValue());
    }

    public static String convert(long number) {
        if (number == 0) {
            return "Không đồng";
        }

        boolean negative = number < 0;
        long n = Math.abs(number);

        StringBuilder result = new StringBuilder();
        int unitIndex = 0;

        while (n > 0) {
            int block = (int) (n % 1000);
            if (block > 0) {
                String blockText = readBlock(block, n >= 1000);
                String unit = UNITS[unitIndex];
                if (!unit.isEmpty()) {
                    blockText += " " + unit;
                }
                if (result.length() > 0) {
                    result.insert(0, blockText + " ");
                } else {
                    result.insert(0, blockText);
                }
            }
            n /= 1000;
            unitIndex++;
        }

        String text = result.toString().trim().replaceAll("\\s+", " ");
        if (text.isEmpty()) {
            return "Không đồng";
        }

        // Capitalize first letter and append "đồng"
        text = Character.toUpperCase(text.charAt(0)) + text.substring(1) + " đồng";
        return negative ? "Âm " + text : text;
    }

    private static String readBlock(int number, boolean hasHigherBlocks) {
        int hundreds = number / 100;
        int remainder = number % 100;
        int tens = remainder / 10;
        int units = remainder % 10;

        StringBuilder sb = new StringBuilder();

        if (hundreds > 0 || hasHigherBlocks) {
            sb.append(DIGITS[hundreds]).append(" trăm");
        }

        if (tens > 1) {
            if (sb.length() > 0) sb.append(" ");
            sb.append(DIGITS[tens]).append(" mươi");
            if (units == 1) {
                sb.append(" mốt");
            } else if (units == 4 && tens >= 2) {
                sb.append(" tư");
            } else if (units == 5) {
                sb.append(" lăm");
            } else if (units > 0) {
                sb.append(" ").append(DIGITS[units]);
            }
        } else if (tens == 1) {
            if (sb.length() > 0) sb.append(" ");
            sb.append("mười");
            if (units == 1) {
                sb.append(" một");
            } else if (units == 5) {
                sb.append(" lăm");
            } else if (units > 0) {
                sb.append(" ").append(DIGITS[units]);
            }
        } else { // tens == 0
            if (units > 0) {
                if (sb.length() > 0) {
                    sb.append(" lẻ ").append(DIGITS[units]);
                } else {
                    sb.append(DIGITS[units]);
                }
            }
        }

        return sb.toString().trim();
    }
}
