package com.smartgrocery.util;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class PackagingOcrParser {

    private static final Pattern BARCODE_PATTERN = Pattern.compile("\\b(\\d{8,14})\\b");
    private static final Pattern MRP_PATTERN = Pattern.compile(
            "(?i)(?:M\\.?R\\.?P\\.?|MAX\\.?\\s*RETAIL\\s*PRICE|RS\\.?|INR|₹)\\s*[:\\-]?\\s*(?:RS\\.?|INR|₹)?\\s*(\\d{1,6}(?:\\.\\d{1,2})?)"
    );
    private static final Pattern LOT_PATTERN = Pattern.compile(
            "(?i)(?:LOT|BATCH|B\\.\\s*NO|L\\.\\s*NO|BATCH\\s*NO)\\s*[:\\-#]?\\s*([A-Z0-9][A-Z0-9\\-/]{2,30})"
    );
    private static final Pattern MFG_LINE_PATTERN = Pattern.compile(
            "(?i)(?:MFG|MFD|PKD|PACKED|MANUFACTURED)(?:\\s*(?:ON|DATE))?\\s*[:\\-]?\\s*([^\\n\\r]{4,25})"
    );
    private static final Pattern EXP_LINE_PATTERN = Pattern.compile(
            "(?i)(?:EXP|EXPIRY|USE\\s*BY|BEST\\s*BEFORE)(?:\\s*(?:DATE|ON))?\\s*[:\\-]?\\s*([^\\n\\r]{4,25})"
    );
    private static final Pattern DATE_TOKEN_PATTERN = Pattern.compile(
            "(?i)(\\d{1,2}[/\\-.]\\d{1,2}[/\\-.]\\d{2,4}|\\d{4}[/\\-.]\\d{1,2}[/\\-.]\\d{1,2}|\\d{1,2}[/\\-.]\\d{2,4}|(?:JAN|FEB|MAR|APR|MAY|JUN|JUL|AUG|SEP|SEPT|OCT|NOV|DEC)[A-Z]*[\\s\\-/]+\\d{2,4})"
    );

    private static final List<DateTimeFormatter> FULL_DATE_FORMATTERS = List.of(
            DateTimeFormatter.ofPattern("d/M/yyyy"),
            DateTimeFormatter.ofPattern("d-M-yyyy"),
            DateTimeFormatter.ofPattern("d.M.yyyy"),
            DateTimeFormatter.ofPattern("d/M/yy"),
            DateTimeFormatter.ofPattern("d-M-yy"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd"),
            DateTimeFormatter.ofPattern("yyyy/MM/dd")
    );

    private static final List<DateTimeFormatter> MONTH_YEAR_FORMATTERS = List.of(
            DateTimeFormatter.ofPattern("M/yyyy"),
            DateTimeFormatter.ofPattern("M-yyyy"),
            DateTimeFormatter.ofPattern("M/yy"),
            DateTimeFormatter.ofPattern("M-yy"),
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("MMM yyyy").toFormatter(Locale.ENGLISH),
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("MMM-yyyy").toFormatter(Locale.ENGLISH),
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("MMM/yyyy").toFormatter(Locale.ENGLISH),
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("MMM yy").toFormatter(Locale.ENGLISH)
    );

    public ParsedPackagingData parse(String rawText) {
        if (!StringUtils.hasText(rawText)) {
            return new ParsedPackagingData(null, null, null, null, null, null, null, BigDecimal.ZERO.setScale(2));
        }

        String normalized = rawText.replaceAll("\\r\\n?", "\n");
        List<String> lines = Arrays.stream(normalized.split("\n"))
                .map(String::trim)
                .filter(s -> s.length() >= 2)
                .toList();

        String brand = null;
        String productName = null;
        for (String line : lines) {
            if (isMetadataNoiseLine(line)) {
                continue;
            }
            if (brand == null && line.length() <= 40) {
                brand = truncate(line, 100);
            } else if (productName == null) {
                productName = truncate(line, 150);
                break;
            }
        }
        if (productName == null && brand != null) {
            productName = brand;
        }

        String barcode = extractFirstGroup(BARCODE_PATTERN, normalized);
        BigDecimal mrp = parseMrp(normalized);
        String lotNumber = extractFirstGroup(LOT_PATTERN, normalized);
        LocalDate mfgDate = extractLabeledDate(MFG_LINE_PATTERN, normalized, false);
        LocalDate expiryDate = extractLabeledDate(EXP_LINE_PATTERN, normalized, true);

        BigDecimal confidence = computeConfidence(productName, barcode, mrp, lotNumber, expiryDate, rawText.length());

        return new ParsedPackagingData(
                productName,
                brand,
                mfgDate,
                expiryDate,
                mrp,
                truncate(lotNumber, 64),
                truncate(barcode, 64),
                confidence
        );
    }

    private BigDecimal parseMrp(String text) {
        Matcher matcher = MRP_PATTERN.matcher(text);
        if (!matcher.find()) {
            return null;
        }
        try {
            return new BigDecimal(matcher.group(1)).setScale(2, RoundingMode.HALF_UP);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private LocalDate extractLabeledDate(Pattern labelPattern, String text, boolean endOfMonthForMonthYear) {
        Matcher labelMatcher = labelPattern.matcher(text);
        if (!labelMatcher.find()) {
            return null;
        }
        String snippet = labelMatcher.group(1);
        Matcher dateMatcher = DATE_TOKEN_PATTERN.matcher(snippet);
        if (!dateMatcher.find()) {
            return null;
        }
        String token = dateMatcher.group(1).trim().replaceAll("\\s+", " ");

        for (DateTimeFormatter fmt : FULL_DATE_FORMATTERS) {
            try {
                return LocalDate.parse(token, fmt);
            } catch (DateTimeParseException ignored) {
            }
        }

        for (DateTimeFormatter fmt : MONTH_YEAR_FORMATTERS) {
            try {
                YearMonth ym = YearMonth.parse(token, fmt);
                return endOfMonthForMonthYear ? ym.atEndOfMonth() : ym.atDay(1);
            } catch (DateTimeParseException ignored) {
            }
        }

        return null;
    }

    private String extractFirstGroup(Pattern pattern, String text) {
        Matcher matcher = pattern.matcher(text);
        return matcher.find() ? matcher.group(1).trim() : null;
    }

    private boolean isMetadataNoiseLine(String line) {
        String lower = line.toLowerCase(Locale.ENGLISH);
        return lower.startsWith("mrp")
                || lower.startsWith("m.r.p")
                || lower.startsWith("mfg")
                || lower.startsWith("mfd")
                || lower.startsWith("exp")
                || lower.startsWith("lot")
                || lower.startsWith("batch")
                || lower.matches("^\\d{8,14}$");
    }

    private BigDecimal computeConfidence(
            String productName,
            String barcode,
            BigDecimal mrp,
            String lotNumber,
            LocalDate expiryDate,
            int rawLength
    ) {
        int score = rawLength >= 15 ? 20 : 5;
        if (productName != null) score += 15;
        if (barcode != null) score += 15;
        if (mrp != null) score += 20;
        if (lotNumber != null) score += 10;
        if (expiryDate != null) score += 20;
        return BigDecimal.valueOf(Math.min(score, 100)).setScale(2, RoundingMode.HALF_UP);
    }

    private String truncate(String val, int maxLen) {
        if (val == null) return null;
        return val.length() <= maxLen ? val : val.substring(0, maxLen);
    }

    public record ParsedPackagingData(
            String productName,
            String brand,
            LocalDate manufacturingDate,
            LocalDate expiryDate,
            BigDecimal mrp,
            String lotNumber,
            String barcode,
            BigDecimal confidenceScore
    ) {
    }
}
