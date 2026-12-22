package com.powerbank.shared.email;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Every email the site sends goes through this shell, so the shell is what has to be right:
 * Arabic and right-to-left, the site's own name on it, the code kept readable, and a message
 * that cannot break the markup.
 */
class EmailTemplatesTest {

    @Test
    void theShellIsArabicAndRightToLeft() {
        String html = EmailTemplates.notice("عنوان", "نص الرسالة");

        assertTrue(html.contains("dir=\"rtl\""), "the mail has to be right-to-left");
        assertTrue(html.contains("lang=\"ar\""), "the mail declares Arabic");
        assertTrue(html.contains("محطات الباور بانك"), "the brand is on the mail");
        assertTrue(html.contains("رسالة تلقائية"), "the footer says it is automatic");
        assertTrue(html.contains("نص الرسالة"), "the body is kept");
    }

    @Test
    void aCodeIsShownInItsOwnBlockAndStaysLeftToRight() {
        String html = EmailTemplates.code("كود تأكيد الحساب", "اكتب الكود", "123456", "صالح 10 دقايق");

        assertTrue(html.contains("123456"));
        assertTrue(html.contains("letter-spacing"), "the digits are spaced out to be readable");
        assertTrue(html.contains("dir=\"ltr\""), "the code itself must not be reversed");
        assertTrue(html.contains("صالح 10 دقايق"));
    }

    @Test
    void aMessageCannotBreakTheMarkup() {
        String html = EmailTemplates.notice("عنوان", "5 < 6 & \"quoted\"");

        assertTrue(html.contains("5 &lt; 6 &amp;"), "the characters that matter are escaped");
        assertFalse(html.contains("< 6"), "no raw markup reaches the mail");
    }
}
