package com.flipphoneguy.contactfix;

public class CountryCodeHelper {

    public static final int CC_NONE       = 0;
    public static final int CC_US         = 1;  // +1
    public static final int CC_ISRAEL     = 2;  // +972
    public static final int CC_UK         = 3;  // +44
    public static final int CC_AUSTRALIA  = 4;  // +61
    public static final int CC_GERMANY    = 5;  // +49
    public static final int CC_FRANCE     = 6;  // +33
    public static final int CC_INDIA      = 7;  // +91
    public static final int CC_BRAZIL     = 8;  // +55
    public static final int CC_MEXICO     = 9;  // +52
    public static final int CC_JAPAN      = 10; // +81
    public static final int CC_SOUTH_KOREA= 11; // +82

    public static final String[] CC_LABELS = {
        "None — don't modify numbers",
        "🇺🇸  US / Canada  (+1)",
        "🇮🇱  Israel  (+972)",
        "🇬🇧  United Kingdom  (+44)",
        "🇦🇺  Australia  (+61)",
        "🇩🇪  Germany  (+49)",
        "🇫🇷  France  (+33)",
        "🇮🇳  India  (+91)",
        "🇧🇷  Brazil  (+55)",
        "🇲🇽  Mexico  (+52)",
        "🇯🇵  Japan  (+81)",
        "🇰🇷  South Korea  (+82)",
    };

    /**
     * Applies the selected country code prefix to a local phone number.
     * Numbers that already start with '+' are left untouched.
     * Returns the original string unchanged if the local-number rule doesn't match.
     */
    public static String apply(String number, int countryCode) {
        if (countryCode == CC_NONE || number == null) return number;
        String trimmed = number.trim();
        if (trimmed.startsWith("+")) return number; // already has IDD prefix

        String digits = trimmed.replaceAll("[^0-9]", "");
        if (digits.isEmpty()) return number;

        switch (countryCode) {

            case CC_US:
                // Local: exactly 10 digits, no leading 0
                if (digits.length() == 10 && !digits.startsWith("0"))
                    return "+1" + digits;
                break;

            case CC_ISRAEL:
                // Mobile/landline local: 10 digits starting with 0 (e.g. 050-1234567)
                if (digits.length() == 10 && digits.startsWith("0"))
                    return "+972" + digits.substring(1);
                // Some old exports drop the leading 0: 9 digits, no leading 0
                if (digits.length() == 9 && !digits.startsWith("0"))
                    return "+972" + digits;
                break;

            case CC_UK:
                // Mobile local: 11 digits starting with 07
                // Landline local: 10–11 digits starting with 0
                if (digits.startsWith("0") && digits.length() >= 10 && digits.length() <= 11)
                    return "+44" + digits.substring(1);
                break;

            case CC_AUSTRALIA:
                // Local: 10 digits starting with 0 (e.g. 0412 345 678)
                if (digits.length() == 10 && digits.startsWith("0"))
                    return "+61" + digits.substring(1);
                break;

            case CC_GERMANY:
            case CC_FRANCE:
                // Variable length, leading 0 indicates local
                if (digits.startsWith("0")) {
                    String prefix = (countryCode == CC_GERMANY) ? "+49" : "+33";
                    return prefix + digits.substring(1);
                }
                break;

            case CC_INDIA:
                // Local: 10 digits, no leading 0
                if (digits.length() == 10 && !digits.startsWith("0"))
                    return "+91" + digits;
                break;

            case CC_BRAZIL:
                // Local: 10 (landline) or 11 (mobile) digits, no leading 0
                if ((digits.length() == 10 || digits.length() == 11) && !digits.startsWith("0"))
                    return "+55" + digits;
                break;

            case CC_MEXICO:
                // Local: 10 digits, no leading 0
                if (digits.length() == 10 && !digits.startsWith("0"))
                    return "+52" + digits;
                break;

            case CC_JAPAN:
                // Local: 10–11 digits starting with 0
                if (digits.startsWith("0") && digits.length() >= 10 && digits.length() <= 11)
                    return "+81" + digits.substring(1);
                break;

            case CC_SOUTH_KOREA:
                // Local: 9–11 digits starting with 0
                if (digits.startsWith("0") && digits.length() >= 9 && digits.length() <= 11)
                    return "+82" + digits.substring(1);
                break;
        }

        return number; // rule didn't match — leave as-is
    }
}
