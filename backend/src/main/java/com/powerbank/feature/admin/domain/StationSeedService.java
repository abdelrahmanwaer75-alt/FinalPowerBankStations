package com.powerbank.feature.admin.domain;

import com.powerbank.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import com.powerbank.feature.station.data.Station;

/**
 * Five hundred demo stations across Egypt, with the size of a station set by the
 * kind of place it stands in: a crowded Cairo district holds a hundred units, a
 * village thirty. Stations inside a city sit about two kilometres apart; a
 * village gets one.
 *
 * Nothing here runs by itself. Deploying this code adds no station to the
 * database: an administrator runs the seed from the admin panel, and the same
 * panel removes every station the seed created in one action. Each row it writes
 * carries the seed key, which is how removal finds them and how nothing entered
 * by hand is ever touched.
 */
@Service
public class StationSeedService {

    public static final String DEFAULT_KEY = "egypt-500";

    /** Capacity and units by the kind of area a station serves. */
    enum Tier {
        METRO(100, 90, 2.0),
        CITY(60, 55, 4.0),
        TOWN(40, 35, 6.0),
        VILLAGE(30, 25, 0.0);

        final int capacity;
        final int units;
        final double spacingKm;

        Tier(int capacity, int units, double spacingKm) {
            this.capacity = capacity;
            this.units = units;
            this.spacingKm = spacingKm;
        }
    }

    private record City(String city, double lat, double lng, Tier tier, int stations, String[] areas) {}

    private record Village(String name, String city) {}

    /** Cairo, Giza and Qalyubia: the crowded districts, two kilometres apart. */
    private static final List<City> CITIES = List.of(
            new City("القاهرة", 30.0444, 31.2357, Tier.METRO, 159, new String[]{"المعادي", "مدينة نصر", "مصر الجديدة", "الزمالك", "وسط البلد", "شبرا", "حلوان", "عين شمس", "المطرية", "الزيتون", "العباسية", "السيدة زينب", "المنيل", "جاردن سيتي", "بولاق", "الوايلي", "حدائق القبة", "روض الفرج", "الخليفة", "دار السلام", "التبين", "15 مايو", "القطامية", "التجمع الأول", "التجمع الخامس", "الرحاب", "مدينتي", "الشروق", "العبور", "بدر", "المقطم", "المعصرة", "الساحل", "الشرابية", "الأميرية", "الزاوية الحمراء", "الموسكي", "عابدين", "الدرب الأحمر", "السيدة عائشة"}),
            new City("الجيزة", 30.0131, 31.2089, Tier.METRO, 84, new String[]{"الدقي", "المهندسين", "العجوزة", "الهرم", "فيصل", "إمبابة", "بولاق الدكرور", "الطالبية", "العمرانية", "أوسيم", "كرداسة", "أبو النمرس", "الصف", "أطفيح", "البدرشين", "العياط", "6 أكتوبر", "الشيخ زايد", "حدائق أكتوبر", "الحوامدية"}),
            new City("شبرا الخيمة", 30.1286, 31.2422, Tier.METRO, 30, new String[]{"شبرا الخيمة", "بيجام", "مسطرد", "بهتيم"}),
            new City("بنها", 30.4667, 31.1833, Tier.METRO, 20, new String[]{"بنها", "كفر الجزار", "بطا"}),
            new City("القناطر الخيرية", 30.1933, 31.1289, Tier.METRO, 12, new String[]{"القناطر", "القلج"}),
            new City("قليوب", 30.1790, 31.2060, Tier.METRO, 10, new String[]{"قليوب"}),
            new City("الخانكة", 30.2130, 31.3550, Tier.METRO, 8, new String[]{"الخانكة"}),
            new City("شبين القناطر", 30.3160, 31.2600, Tier.METRO, 7, new String[]{"شبين القناطر"}),
            new City("طوخ", 30.5000, 31.2000, Tier.METRO, 7, new String[]{"طوخ"}),
            new City("كفر شكر", 30.5600, 31.2700, Tier.METRO, 6, new String[]{"كفر شكر"}),
            new City("الصف", 29.9800, 31.2900, Tier.METRO, 6, new String[]{"الصف"}),
            new City("أطفيح", 29.7000, 31.2500, Tier.METRO, 5, new String[]{"أطفيح"}),
            new City("العياط", 29.6200, 31.2500, Tier.METRO, 5, new String[]{"العياط"}),
            new City("البدرشين", 29.8600, 31.2700, Tier.METRO, 5, new String[]{"البدرشين"}),
            new City("الحوامدية", 29.8900, 31.2600, Tier.METRO, 5, new String[]{"الحوامدية"}),
            new City("الإسكندرية", 31.2001, 29.9187, Tier.CITY, 65, new String[]{"سموحة", "سيدي جابر", "محرم بك", "العطارين", "المنتزه", "كرموز", "العامرية", "العجمي", "برج العرب", "أبو قير", "المندرة", "سيدي بشر", "جليم", "الشاطبي", "الأنفوشي", "الدخيلة", "المكس", "البيطاش"}),
            new City("طنطا", 30.7865, 31.0004, Tier.CITY, 15, new String[]{"طنطا", "سبرباي", "الغربية"}),
            new City("المحلة الكبرى", 30.9706, 31.1667, Tier.CITY, 15, new String[]{"المحلة", "شبرا بابل", "المنشية"}),
            new City("المنصورة", 31.0409, 31.3785, Tier.CITY, 19, new String[]{"المنصورة", "طلخا", "ميت حدر", "كفر البطيخ"}),
            new City("الزقازيق", 30.5877, 31.5020, Tier.CITY, 13, new String[]{"الزقازيق", "القومية", "شيبة"}),
            new City("دمياط", 31.4165, 31.8133, Tier.CITY, 12, new String[]{"دمياط", "كفر سعد", "الروضة"}),
            new City("بورسعيد", 31.2653, 32.3019, Tier.CITY, 14, new String[]{"بورسعيد", "الشرق", "المناخ", "الزهور"}),
            new City("الإسماعيلية", 30.5965, 32.2715, Tier.CITY, 14, new String[]{"الإسماعيلية", "الشيخ زايد", "فايد"}),
            new City("السويس", 29.9668, 32.5498, Tier.CITY, 14, new String[]{"السويس", "الأربعين", "عتاقة"}),
            new City("دمنهور", 31.0341, 30.4682, Tier.CITY, 12, new String[]{"دمنهور", "شبراخيت", "إيتاي البارود"}),
            new City("كفر الشيخ", 31.1107, 30.9388, Tier.CITY, 11, new String[]{"كفر الشيخ", "سخا", "قلين"}),
            new City("شبين الكوم", 30.5556, 31.0090, Tier.CITY, 12, new String[]{"شبين الكوم", "منوف", "سرس الليان"}),
            new City("بني سويف", 29.0744, 31.0979, Tier.CITY, 11, new String[]{"بني سويف", "الواسطى", "ببا"}),
            new City("الفيوم", 29.3084, 30.8428, Tier.CITY, 12, new String[]{"الفيوم", "سنورس", "إطسا"}),
            new City("المنيا", 28.1099, 30.7503, Tier.CITY, 12, new String[]{"المنيا", "سمالوط", "مطاي"}),
            new City("أسيوط", 27.1809, 31.1837, Tier.CITY, 15, new String[]{"أسيوط", "الوليدية", "أبنوب", "ديروط"}),
            new City("سوهاج", 26.5591, 31.6957, Tier.CITY, 12, new String[]{"سوهاج", "طهطا", "المنشأة"}),
            new City("قنا", 26.1551, 32.7160, Tier.CITY, 11, new String[]{"قنا", "قوص", "دشنا"}),
            new City("الأقصر", 25.6872, 32.6396, Tier.CITY, 12, new String[]{"الأقصر", "البياضية", "الطود"}),
            new City("أسوان", 24.0889, 32.8998, Tier.CITY, 11, new String[]{"أسوان", "كوم أمبو", "إدفو"}),
            new City("الغردقة", 27.2579, 33.8116, Tier.CITY, 12, new String[]{"الغردقة", "الدهار", "السقالة"}),
            new City("شرم الشيخ", 27.9158, 34.3300, Tier.CITY, 11, new String[]{"شرم الشيخ", "نبق", "الهضبة"}),
            new City("العريش", 31.1310, 33.7980, Tier.CITY, 9, new String[]{"العريش"}),
            new City("رفح", 31.2900, 34.2400, Tier.TOWN, 3, new String[]{"رفح"}),
            new City("الشيخ زويد", 31.2100, 34.1000, Tier.TOWN, 2, new String[]{"الشيخ زويد"}),
            new City("بئر العبد", 31.0100, 33.0100, Tier.TOWN, 3, new String[]{"بئر العبد"}),
            new City("نخل", 29.9000, 33.7500, Tier.TOWN, 2, new String[]{"نخل"}),
            new City("سانت كاترين", 28.5560, 33.9750, Tier.TOWN, 2, new String[]{"سانت كاترين"}),
            new City("طابا", 29.4900, 34.8900, Tier.TOWN, 2, new String[]{"طابا"}),
            new City("رأس سدر", 29.5900, 32.7000, Tier.TOWN, 3, new String[]{"رأس سدر"}),
            new City("أبو زنيمة", 29.0300, 33.1000, Tier.TOWN, 2, new String[]{"أبو زنيمة"}),
            new City("القصير", 26.1000, 34.2800, Tier.TOWN, 3, new String[]{"القصير"}),
            new City("رأس غارب", 28.3600, 33.0800, Tier.TOWN, 3, new String[]{"رأس غارب"}),
            new City("شلاتين", 23.1300, 35.5900, Tier.TOWN, 2, new String[]{"شلاتين"}),
            new City("الضبعة", 31.0300, 28.4300, Tier.TOWN, 2, new String[]{"الضبعة"}),
            new City("سيدي براني", 31.6100, 25.9300, Tier.TOWN, 2, new String[]{"سيدي براني"}),
            new City("الحمام", 30.8400, 29.3900, Tier.TOWN, 3, new String[]{"الحمام"}),
            new City("رأس الحكمة", 31.1300, 27.8500, Tier.TOWN, 2, new String[]{"رأس الحكمة"}),
            new City("برج العرب الجديدة", 30.8700, 29.5700, Tier.TOWN, 4, new String[]{"برج العرب الجديدة"}),
            new City("رشيد", 31.4000, 30.4200, Tier.TOWN, 4, new String[]{"رشيد"}),
            new City("أخميم", 26.5600, 31.7500, Tier.TOWN, 4, new String[]{"أخميم"}),
            new City("أبو قرقاص", 27.9300, 30.8400, Tier.TOWN, 3, new String[]{"أبو قرقاص"}),
            new City("منفلوط", 27.3100, 30.9700, Tier.TOWN, 3, new String[]{"منفلوط"}),
            new City("طما", 26.6400, 31.6300, Tier.TOWN, 3, new String[]{"طما"}),
            new City("تلا", 30.6800, 30.9400, Tier.TOWN, 3, new String[]{"تلا"}),
            new City("الشهداء", 30.6000, 30.9000, Tier.TOWN, 2, new String[]{"الشهداء"}),
            new City("الباجور", 30.5400, 31.0700, Tier.TOWN, 2, new String[]{"الباجور"}),
            new City("بركة السبع", 30.6300, 31.0800, Tier.TOWN, 2, new String[]{"بركة السبع"}),
            new City("سمنود", 30.9600, 31.2400, Tier.TOWN, 3, new String[]{"سمنود"}),
            new City("السنطة", 30.8400, 31.0200, Tier.TOWN, 2, new String[]{"السنطة"}),
            new City("قطور", 30.9800, 30.9400, Tier.TOWN, 2, new String[]{"قطور"}),
            new City("بيلا", 31.1700, 31.2300, Tier.TOWN, 3, new String[]{"بيلا"}),
            new City("الرياض", 31.2300, 30.8500, Tier.TOWN, 2, new String[]{"الرياض"}),
            new City("الحامول", 31.3200, 30.9800, Tier.TOWN, 2, new String[]{"الحامول"}),
            new City("بلطيم", 31.5800, 31.0800, Tier.TOWN, 3, new String[]{"بلطيم"}),
            new City("مطوبس", 31.3200, 30.5500, Tier.TOWN, 2, new String[]{"مطوبس"}),
            new City("أبو حمص", 31.1300, 30.3300, Tier.TOWN, 3, new String[]{"أبو حمص"}),
            new City("الدلنجات", 30.8300, 30.5500, Tier.TOWN, 2, new String[]{"الدلنجات"}),
            new City("كوم حمادة", 30.7600, 30.7000, Tier.TOWN, 2, new String[]{"كوم حمادة"}),
            new City("وادي النطرون", 30.4000, 30.3700, Tier.TOWN, 2, new String[]{"وادي النطرون"}),
            new City("فارسكور", 31.3300, 31.7600, Tier.TOWN, 3, new String[]{"فارسكور"}),
            new City("المنزلة", 31.1600, 31.9400, Tier.TOWN, 3, new String[]{"المنزلة"}),
            new City("شربين", 31.1900, 31.4800, Tier.TOWN, 2, new String[]{"شربين"}),
            new City("بلقاس", 31.2100, 31.3600, Tier.TOWN, 3, new String[]{"بلقاس"}),
            new City("نبروه", 31.0900, 31.3000, Tier.TOWN, 2, new String[]{"نبروه"}),
            new City("فاقوس", 30.7300, 31.8000, Tier.TOWN, 3, new String[]{"فاقوس"}),
            new City("أبو كبير", 30.7300, 31.6700, Tier.TOWN, 2, new String[]{"أبو كبير"}),
            new City("ههيا", 30.6700, 31.5900, Tier.TOWN, 2, new String[]{"ههيا"}),
            new City("كفر صقر", 30.8000, 31.6000, Tier.TOWN, 2, new String[]{"كفر صقر"}),
            new City("الحسينية", 30.8500, 31.9000, Tier.TOWN, 2, new String[]{"الحسينية"}),
            new City("تمي الأمديد", 30.9500, 31.5300, Tier.TOWN, 2, new String[]{"تمي الأمديد"}),
            new City("السنبلاوين", 30.8700, 31.4200, Tier.TOWN, 2, new String[]{"السنبلاوين"}),
            new City("بني عبيد", 30.7000, 31.5000, Tier.TOWN, 2, new String[]{"بني عبيد"}),
            new City("الجمالية", 31.1800, 31.8500, Tier.TOWN, 2, new String[]{"الجمالية"}),
            new City("المطرية", 31.1900, 31.6500, Tier.TOWN, 2, new String[]{"المطرية"}),
            new City("قفط", 26.0000, 32.8000, Tier.TOWN, 3, new String[]{"قفط"}),
            new City("دشنا", 26.1200, 32.7500, Tier.TOWN, 3, new String[]{"دشنا"}),
            new City("فرشوط", 26.1000, 32.2900, Tier.TOWN, 2, new String[]{"فرشوط"}),
            new City("أرمنت", 25.6200, 32.7000, Tier.TOWN, 3, new String[]{"أرمنت"}),
            new City("الطود", 25.5700, 32.6700, Tier.TOWN, 2, new String[]{"الطود"}),
            new City("دراو", 24.4000, 32.9300, Tier.TOWN, 2, new String[]{"دراو"}),
            new City("نصر النوبة", 24.2000, 32.8500, Tier.TOWN, 2, new String[]{"نصر النوبة"}),
            new City("مطروح", 31.3543, 27.2373, Tier.TOWN, 4, new String[]{"مطروح"}),
            new City("السادات", 30.3600, 30.5200, Tier.TOWN, 3, new String[]{"السادات"}),
            new City("العاشر من رمضان", 30.3000, 31.7500, Tier.TOWN, 5, new String[]{"العاشر من رمضان"}),
            new City("السادس من أكتوبر", 29.9300, 30.9200, Tier.TOWN, 5, new String[]{"السادس من أكتوبر"}),
            new City("الشيخ زايد", 30.0100, 30.9700, Tier.TOWN, 4, new String[]{"الشيخ زايد"}),
            new City("مدينة بدر", 30.1400, 31.7100, Tier.TOWN, 3, new String[]{"مدينة بدر"}),
            new City("العبور", 30.2200, 31.4700, Tier.TOWN, 3, new String[]{"العبور"}),
            new City("الشروق", 30.1600, 31.6100, Tier.TOWN, 3, new String[]{"الشروق"}),
            new City("القاهرة الجديدة", 30.0300, 31.4700, Tier.TOWN, 5, new String[]{"القاهرة الجديدة"}),
            new City("الخارجة", 25.4514, 30.5464, Tier.TOWN, 3, new String[]{"الخارجة"}),
            new City("الداخلة", 25.5100, 28.9800, Tier.TOWN, 2, new String[]{"الداخلة"}),
            new City("الفرافرة", 27.0600, 27.9700, Tier.TOWN, 1, new String[]{"الفرافرة"}),
            new City("السلوم", 31.5500, 25.1500, Tier.TOWN, 1, new String[]{"السلوم"}),
            new City("أبو سمبل", 22.3400, 31.6200, Tier.TOWN, 1, new String[]{"أبو سمبل"}),
            new City("رأس البر", 31.5200, 31.8400, Tier.TOWN, 1, new String[]{"رأس البر"}));

    /** One station each: the smallest places, at the smallest size. */
    /**
     * One station each: the smallest places, placed a few kilometres out from the
     * city they belong to rather than surveyed to the metre.
     */
    private static final List<Village> VILLAGES = List.of(
            new Village("شنوان", "شبين الكوم"),
            new Village("سرس الليان", "شبين الكوم"),
            new Village("ميت مسعود", "شبين الكوم"),
            new Village("زاوية الناعورة", "شبين الكوم"),
            new Village("دروة", "شبين الكوم"),
            new Village("شبرا خلفون", "شبين الكوم"),
            new Village("أبو المطامير", "دمنهور"),
            new Village("حوش عيسى", "دمنهور"),
            new Village("الرحمانية", "دمنهور"),
            new Village("شبراخيت", "دمنهور"),
            new Village("المحمودية", "دمنهور"),
            new Village("زاوية غزال", "دمنهور"),
            new Village("أبو حماد", "الزقازيق"),
            new Village("الإبراهيمية", "الزقازيق"),
            new Village("ديرب نجم", "الزقازيق"),
            new Village("مشتول السوق", "الزقازيق"),
            new Village("صان الحجر", "الزقازيق"),
            new Village("القنايات", "الزقازيق"),
            new Village("قلج", "بنها"),
            new Village("سندنهور", "بنها"),
            new Village("ميت كنانة", "بنها"),
            new Village("شما", "بنها"),
            new Village("زفتى", "طنطا"),
            new Village("بسيون", "طنطا"),
            new Village("صندفا", "طنطا"),
            new Village("الهياتم", "المحلة الكبرى"),
            new Village("ميت غمر", "المنصورة"),
            new Village("دكرنس", "المنصورة"),
            new Village("منية النصر", "المنصورة"),
            new Village("الستاموني", "المنصورة"),
            new Village("سمادون", "المنصورة"),
            new Village("الجمالية", "المنصورة"),
            new Village("فوة", "كفر الشيخ"),
            new Village("سيدي سالم", "كفر الشيخ"),
            new Village("قلين", "كفر الشيخ"),
            new Village("الحدادي", "كفر الشيخ"),
            new Village("أبو بدوي", "كفر الشيخ"),
            new Village("مصيف بلطيم", "كفر الشيخ"),
            new Village("ناصر", "بني سويف"),
            new Village("ببا", "بني سويف"),
            new Village("الفشن", "بني سويف"),
            new Village("سمسطا", "بني سويف"),
            new Village("أهناسيا", "بني سويف"),
            new Village("الواسطى", "بني سويف"),
            new Village("سمالوط", "المنيا"),
            new Village("مطاي", "المنيا"),
            new Village("بني مزار", "المنيا"),
            new Village("مغاغة", "المنيا"),
            new Village("العدوة", "المنيا"),
            new Village("دير مواس", "المنيا"),
            new Village("القوصية", "أسيوط"),
            new Village("ساحل سليم", "أسيوط"),
            new Village("البداري", "أسيوط"),
            new Village("صدفا", "أسيوط"),
            new Village("الغنايم", "أسيوط"),
            new Village("ديروط", "أسيوط"),
            new Village("المنشأة", "سوهاج"),
            new Village("المراغة", "سوهاج"),
            new Village("البلينا", "سوهاج"),
            new Village("جهينة", "سوهاج"),
            new Village("العسيرات", "سوهاج"),
            new Village("ساقلته", "سوهاج"),
            new Village("دار السلام", "سوهاج"),
            new Village("أبوتشت", "قنا"),
            new Village("قوص", "قنا"),
            new Village("الوقف", "قنا"),
            new Village("نقادة", "قنا"),
            new Village("دشنا", "قنا"),
            new Village("البياضية", "الأقصر"),
            new Village("الزينية", "الأقصر"),
            new Village("القرنة", "الأقصر"),
            new Village("إسنا", "الأقصر"),
            new Village("أرمنت", "الأقصر"),
            new Village("كوم أمبو", "أسوان"),
            new Village("إدفو", "أسوان"),
            new Village("كلابشة", "أسوان"),
            new Village("دراو", "أسوان"),
            new Village("برنيس", "الغردقة"),
            new Village("أبو رماد", "الغردقة"),
            new Village("سفاجا", "الغردقة"),
            new Village("قاطية", "العريش"),
            new Village("بالوظة", "العريش"),
            new Village("رابعة", "العريش"),
            new Village("الجورة", "العريش"),
            new Village("سيدي عبد الرحمن", "مطروح"),
            new Village("فوكة", "مطروح"),
            new Village("الزيات", "مطروح"),
            new Village("أم الرخم", "مطروح"),
            new Village("موط", "الخارجة"),
            new Village("بلاط", "الخارجة"),
            new Village("القصر", "الخارجة"),
            new Village("باريس", "الخارجة"),
            new Village("إطسا", "الفيوم"),
            new Village("سنورس", "الفيوم"),
            new Village("يوسف الصديق", "الفيوم"),
            new Village("أبشواي", "الفيوم"),
            new Village("طامية", "الفيوم"),
            new Village("منشأة ناصر", "المنيا"));

    /** The English name of each city in the table above. */
    private static final Map<String, String> CITY_EN = Map.ofEntries(
            Map.entry("القاهرة", "Cairo"),
            Map.entry("الجيزة", "Giza"),
            Map.entry("شبرا الخيمة", "Shubra El Kheima"),
            Map.entry("بنها", "Banha"),
            Map.entry("القناطر الخيرية", "Qanater El Khayreya"),
            Map.entry("قليوب", "Qalyub"),
            Map.entry("الخانكة", "Khanka"),
            Map.entry("شبين القناطر", "Shibin El Qanater"),
            Map.entry("طوخ", "Toukh"),
            Map.entry("كفر شكر", "Kafr Shukr"),
            Map.entry("الصف", "El Saff"),
            Map.entry("أطفيح", "Atfih"),
            Map.entry("العياط", "El Ayat"),
            Map.entry("البدرشين", "Badrashin"),
            Map.entry("الحوامدية", "Hawamdiya"),
            Map.entry("الإسكندرية", "Alexandria"),
            Map.entry("طنطا", "Tanta"),
            Map.entry("المحلة الكبرى", "El Mahalla El Kubra"),
            Map.entry("المنصورة", "Mansoura"),
            Map.entry("الزقازيق", "Zagazig"),
            Map.entry("دمياط", "Damietta"),
            Map.entry("بورسعيد", "Port Said"),
            Map.entry("الإسماعيلية", "Ismailia"),
            Map.entry("السويس", "Suez"),
            Map.entry("دمنهور", "Damanhour"),
            Map.entry("كفر الشيخ", "Kafr El Sheikh"),
            Map.entry("شبين الكوم", "Shebin El Kom"),
            Map.entry("بني سويف", "Beni Suef"),
            Map.entry("الفيوم", "Fayoum"),
            Map.entry("المنيا", "Minya"),
            Map.entry("أسيوط", "Assiut"),
            Map.entry("سوهاج", "Sohag"),
            Map.entry("قنا", "Qena"),
            Map.entry("الأقصر", "Luxor"),
            Map.entry("أسوان", "Aswan"),
            Map.entry("الغردقة", "Hurghada"),
            Map.entry("شرم الشيخ", "Sharm El Sheikh"),
            Map.entry("العريش", "Arish"),
            Map.entry("رفح", "Rafah"),
            Map.entry("الشيخ زويد", "Sheikh Zuweid"),
            Map.entry("بئر العبد", "Bir El Abd"),
            Map.entry("نخل", "Nakhl"),
            Map.entry("سانت كاترين", "Saint Catherine"),
            Map.entry("طابا", "Taba"),
            Map.entry("رأس سدر", "Ras Sedr"),
            Map.entry("أبو زنيمة", "Abu Zenima"),
            Map.entry("القصير", "Quseir"),
            Map.entry("رأس غارب", "Ras Gharib"),
            Map.entry("شلاتين", "Shalateen"),
            Map.entry("الضبعة", "Dabaa"),
            Map.entry("سيدي براني", "Sidi Barrani"),
            Map.entry("الحمام", "El Hammam"),
            Map.entry("رأس الحكمة", "Ras El Hekma"),
            Map.entry("برج العرب الجديدة", "New Borg El Arab"),
            Map.entry("رشيد", "Rosetta"),
            Map.entry("أخميم", "Akhmim"),
            Map.entry("أبو قرقاص", "Abu Qurqas"),
            Map.entry("منفلوط", "Manfalut"),
            Map.entry("طما", "Tima"),
            Map.entry("تلا", "Tala"),
            Map.entry("الشهداء", "El Shohada"),
            Map.entry("الباجور", "Bagour"),
            Map.entry("بركة السبع", "Birket El Sab"),
            Map.entry("سمنود", "Samannoud"),
            Map.entry("السنطة", "El Santa"),
            Map.entry("قطور", "Qutour"),
            Map.entry("بيلا", "Biala"),
            Map.entry("الرياض", "Riyadh"),
            Map.entry("الحامول", "El Hamoul"),
            Map.entry("بلطيم", "Baltim"),
            Map.entry("مطوبس", "Motobas"),
            Map.entry("أبو حمص", "Abu Homs"),
            Map.entry("الدلنجات", "Delengat"),
            Map.entry("كوم حمادة", "Kom Hamada"),
            Map.entry("وادي النطرون", "Wadi El Natrun"),
            Map.entry("فارسكور", "Faraskour"),
            Map.entry("المنزلة", "Manzala"),
            Map.entry("شربين", "Sherbin"),
            Map.entry("بلقاس", "Belqas"),
            Map.entry("نبروه", "Nabrouh"),
            Map.entry("فاقوس", "Faqous"),
            Map.entry("أبو كبير", "Abu Kebir"),
            Map.entry("ههيا", "Hehia"),
            Map.entry("كفر صقر", "Kafr Saqr"),
            Map.entry("الحسينية", "Husseinieh"),
            Map.entry("تمي الأمديد", "Tami El Amdid"),
            Map.entry("السنبلاوين", "Sinbillawain"),
            Map.entry("بني عبيد", "Beni Obeid"),
            Map.entry("الجمالية", "Gamaliya"),
            Map.entry("المطرية", "Matariya"),
            Map.entry("قفط", "Qift"),
            Map.entry("دشنا", "Dishna"),
            Map.entry("فرشوط", "Farshout"),
            Map.entry("أرمنت", "Armant"),
            Map.entry("الطود", "El Tod"),
            Map.entry("دراو", "Draw"),
            Map.entry("نصر النوبة", "Nasr El Nuba"),
            Map.entry("مطروح", "Matrouh"),
            Map.entry("السادات", "Sadat City"),
            Map.entry("العاشر من رمضان", "10th of Ramadan"),
            Map.entry("السادس من أكتوبر", "6th of October"),
            Map.entry("الشيخ زايد", "Sheikh Zayed"),
            Map.entry("مدينة بدر", "Badr City"),
            Map.entry("العبور", "Obour"),
            Map.entry("الشروق", "Shorouk"),
            Map.entry("القاهرة الجديدة", "New Cairo"),
            Map.entry("الخارجة", "Kharga"),
            Map.entry("الداخلة", "Dakhla"),
            Map.entry("الفرافرة", "Farafra"),
            Map.entry("السلوم", "Sallum"),
            Map.entry("أبو سمبل", "Abu Simbel"),
            Map.entry("رأس البر", "Ras El Bar")
    );

    private static String english(String arabic) {
        return CITY_EN.getOrDefault(arabic, arabic);
    }

    private final JdbcTemplate jdbc;

    public StationSeedService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** What the seed would create, without writing anything. */
    public Map<String, Object> preview() {
        Map<String, Integer> byTier = new LinkedHashMap<>();
        List<Map<String, Object>> sample = new ArrayList<>();
        int total = 0;
        int units = 0;
        for (Planned plan : plan()) {
            byTier.merge(plan.tier.name(), 1, Integer::sum);
            total++;
            units += plan.tier.units;
            if (sample.size() < 8) {
                sample.add(Map.of("name", plan.name, "nameEn", plan.nameEn, "city", plan.city,
                        "capacity", plan.tier.capacity,
                        "units", plan.tier.units, "lat", plan.lat, "lng", plan.lng));
            }
        }
        Map<String, Integer> capacities = new LinkedHashMap<>();
        for (Tier tier : Tier.values()) {
            capacities.put(tier.name(), tier.capacity);
        }
        Map<String, Integer> unitCounts = new LinkedHashMap<>();
        for (Tier tier : Tier.values()) {
            unitCounts.put(tier.name(), tier.units);
        }
        return Map.of(
                "stations", total,
                "powerBanks", units,
                "byTier", byTier,
                "capacityByTier", capacities,
                "unitsByTier", unitCounts,
                "sample", sample);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> status(String key) {
        Integer stations = jdbc.queryForObject(
                "SELECT COUNT(*) FROM stations WHERE seed_key = ?", Integer.class, key);
        Integer units = jdbc.queryForObject(
                "SELECT COUNT(*) FROM powerbanks p JOIN stations s ON s.id = p.station_id WHERE s.seed_key = ?",
                Integer.class, key);
        return Map.of("key", key, "stations", stations == null ? 0 : stations,
                "powerBanks", units == null ? 0 : units);
    }

    /** Creates the seed. Running it twice changes nothing the second time. */
    @Transactional
    public Map<String, Object> seed(String key) {
        Map<String, Object> existing = status(key);
        if (((Integer) existing.get("stations")) > 0) {
            return Map.of("created", false, "alreadyThere", existing);
        }
        List<Planned> plans = plan();
        String prefix = "SD-" + key.replaceAll("[^A-Za-z0-9]", "").toUpperCase() + "-";
        int madeStations = 0;
        int madeUnits = 0;
        List<Object[]> unitRows = new ArrayList<>(4096);
        for (Planned plan : plans) {
            String cityEn = english(plan.city);
            jdbc.update("INSERT INTO stations (name, address, city, name_ar, name_en, address_ar, address_en, "
                            + "city_ar, city_en, latitude, longitude, total_capacity, "
                            + "opening_hours, contact_phone, description, status, seed_key) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NULL, ?, 'ACTIVE', ?)",
                    plan.nameEn, plan.addressEn, cityEn,
                    plan.name, plan.nameEn, plan.address, plan.addressEn, plan.city, cityEn,
                    BigDecimal.valueOf(plan.lat).setScale(7, RoundingMode.HALF_UP),
                    BigDecimal.valueOf(plan.lng).setScale(7, RoundingMode.HALF_UP), plan.tier.capacity,
                    plan.tier == Tier.METRO || plan.tier == Tier.CITY ? "24 hours" : "09:00 - 23:00",
                    plan.tier == Tier.VILLAGE
                            ? "محطة تجريبية في قرية / Demo station in a village"
                            : "محطة تجريبية ضمن تغطية الجمهورية / Demo station in the national coverage",
                    key);
            Long stationId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
            madeStations++;
            for (int i = 0; i < plan.tier.units; i++) {
                unitRows.add(new Object[]{prefix + (madeUnits + i + 1), "PowerCore 10000", stationId, "AVAILABLE"});
            }
            madeUnits += plan.tier.units;
            if (unitRows.size() >= 2000) {
                flushUnits(unitRows);
            }
        }
        flushUnits(unitRows);
        return Map.of("created", true, "stations", madeStations, "powerBanks", madeUnits, "key", key);
    }

    /** Writes the power banks in large batches, so a thousand stations are not a thousand round trips. */
    private void flushUnits(List<Object[]> rows) {
        if (rows.isEmpty()) return;
        jdbc.batchUpdate("INSERT INTO powerbanks (serial_number, model, station_id, status) VALUES (?, ?, ?, ?)", rows);
        rows.clear();
    }

    /** Removes every station this key created, and refuses while any of them is in use. */
    @Transactional
    public Map<String, Object> remove(String key) {
        Integer rentals = jdbc.queryForObject(
                "SELECT COUNT(*) FROM rentals r JOIN stations s ON s.id = r.pickup_station_id WHERE s.seed_key = ?",
                Integer.class, key);
        Integer holds = jdbc.queryForObject(
                "SELECT COUNT(*) FROM reservations v JOIN stations s ON s.id = v.station_id WHERE s.seed_key = ?",
                Integer.class, key);
        int inUse = (rentals == null ? 0 : rentals) + (holds == null ? 0 : holds);
        if (inUse > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "SEED_IN_USE",
                    "These stations have " + inUse + " rentals or reservations. Clear them before removing the seed.");
        }
        int units = jdbc.update("DELETE p FROM powerbanks p JOIN stations s ON s.id = p.station_id "
                + "WHERE s.seed_key = ?", key);
        int stations = jdbc.update("DELETE FROM stations WHERE seed_key = ?", key);
        return Map.of("removed", true, "stations", stations, "powerBanks", units, "key", key);
    }

    // ------------------------------------------------------------------ plans

    private record Planned(String name, String address, String city, String nameEn, String addressEn,
                           double lat, double lng, Tier tier) {}

    private List<Planned> plan() {
        List<Planned> plans = new ArrayList<>();
        for (City city : CITIES) {
            plans.addAll(place(city));
        }
        Map<String, City> anchors = new java.util.HashMap<>();
        for (City city : CITIES) {
            anchors.putIfAbsent(city.city(), city);
        }
        int index = 0;
        for (Village village : VILLAGES) {
            City parent = anchors.getOrDefault(village.city(), CITIES.get(0));
            // Villages sit 12 to 24 km out from their city, at fixed intervals around it.
            double angle = Math.toRadians((index * 137.5) % 360);
            double radiusKm = 12 + (index % 4) * 4;
            double lat = parent.lat() + Math.cos(angle) * radiusKm / 111.0;
            double lng = parent.lng() + Math.sin(angle) * radiusKm
                    / (111.0 * Math.cos(Math.toRadians(parent.lat())));
            String cityEn = english(parent.city());
            plans.add(new Planned("محطة " + village.name(), village.name() + " - " + parent.city(),
                    parent.city(), "Station " + village.name() + " - " + cityEn,
                    village.name() + ", " + cityEn, lat, lng, Tier.VILLAGE));
            index++;
        }
        return plans;
    }

    /**
     * Lays the stations of one city on a square ring around its centre, one ring
     * per step of the tier's spacing, so neighbours end up about that far apart.
     */
    private List<Planned> place(City city) {
        List<Planned> out = new ArrayList<>();
        double latStep = city.tier.spacingKm / 111.0;
        double lngStep = city.tier.spacingKm / (111.0 * Math.cos(Math.toRadians(city.lat)));
        int placed = 0;
        int ring = 0;
        while (placed < city.stations) {
            List<int[]> cells = ringCells(ring);
            for (int[] cell : cells) {
                if (placed >= city.stations) break;
                String area = city.areas()[placed % city.areas().length];
                int lap = placed / city.areas().length;
                String name = lap == 0 ? area : area + " " + (lap + 1);
                double lat = city.lat + cell[1] * latStep;
                double lng = city.lng + cell[0] * lngStep;
                String cityEn = english(city.city());
                out.add(new Planned("محطة " + name, name + " - " + city.city(), city.city(),
                        cityEn + " Station " + (placed + 1), cityEn + ", Egypt",
                        lat, lng, city.tier));
                placed++;
            }
            ring++;
            if (ring > 40) break;
        }
        return out;
    }

    /** The cells of one square ring: 1 cell at the centre, 8 in the first ring, and so on. */
    private List<int[]> ringCells(int ring) {
        List<int[]> cells = new ArrayList<>();
        if (ring == 0) {
            cells.add(new int[]{0, 0});
            return cells;
        }
        for (int x = -ring; x <= ring; x++) {
            for (int y = -ring; y <= ring; y++) {
                if (Math.max(Math.abs(x), Math.abs(y)) == ring) {
                    cells.add(new int[]{x, y});
                }
            }
        }
        return cells;
    }
}
