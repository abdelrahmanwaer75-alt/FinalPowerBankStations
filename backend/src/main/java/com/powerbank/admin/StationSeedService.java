package com.powerbank.admin;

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

    private record Village(String name, String city, double lat, double lng) {}

    /** Cairo, Giza and Qalyubia: the crowded districts, two kilometres apart. */
    private static final List<City> CITIES = List.of(
            new City("القاهرة", 30.0444, 31.2357, Tier.METRO, 120, new String[]{
                    "المعادي", "مدينة نصر", "مصر الجديدة", "الزمالك", "وسط البلد", "شبرا", "حلوان",
                    "عين شمس", "المطرية", "الزيتون", "العباسية", "السيدة زينب", "المنيل", "جاردن سيتي",
                    "بولاق", "الوايلي", "حدائق القبة", "روض الفرج", "الخليفة", "دار السلام", "التبين",
                    "15 مايو", "القطامية", "التجمع الأول", "التجمع الخامس", "الرحاب", "مدينتي",
                    "الشروق", "العبور", "بدر", "المقطم", "المعصرة", "الساحل", "الشرابية", "الأميرية",
                    "الزاوية الحمراء", "الموسكي", "عابدين", "الدرب الأحمر", "السيدة عائشة"}),
            new City("الجيزة", 30.0131, 31.2089, Tier.METRO, 65, new String[]{
                    "الدقي", "المهندسين", "العجوزة", "الهرم", "فيصل", "إمبابة", "بولاق الدكرور",
                    "الطالبية", "العمرانية", "أوسيم", "كرداسة", "أبو النمرس", "الصف", "أطفيح",
                    "البدرشين", "العياط", "6 أكتوبر", "الشيخ زايد", "حدائق أكتوبر", "الحوامدية"}),
            new City("شبرا الخيمة", 30.1286, 31.2422, Tier.METRO, 25, new String[]{
                    "شبرا الخيمة", "بيجام", "مسطرد", "بهتيم"}),
            new City("بنها", 30.4667, 31.1833, Tier.METRO, 15, new String[]{
                    "بنها", "كفر الجزار", "بطا"}),
            new City("القناطر الخيرية", 30.1933, 31.1289, Tier.METRO, 10, new String[]{
                    "القناطر", "القلج"}),

            new City("الإسكندرية", 31.2001, 29.9187, Tier.CITY, 54, new String[]{
                    "سموحة", "سيدي جابر", "محرم بك", "العطارين", "المنتزه", "كرموز", "العامرية",
                    "العجمي", "برج العرب", "أبو قير", "المندرة", "سيدي بشر", "جليم", "الشاطبي",
                    "الأنفوشي", "الدخيلة", "المكس", "البيطاش"}),
            new City("طنطا", 30.7865, 31.0004, Tier.CITY, 10, new String[]{"طنطا", "سبرباي", "الغربية"}),
            new City("المحلة الكبرى", 30.9706, 31.1667, Tier.CITY, 10, new String[]{"المحلة", "شبرا بابل", "المنشية"}),
            new City("المنصورة", 31.0409, 31.3785, Tier.CITY, 12, new String[]{"المنصورة", "طلخا", "ميت حدر", "كفر البطيخ"}),
            new City("الزقازيق", 30.5877, 31.5020, Tier.CITY, 8, new String[]{"الزقازيق", "القومية", "شيبة"}),
            new City("دمياط", 31.4165, 31.8133, Tier.CITY, 6, new String[]{"دمياط", "كفر سعد", "الروضة"}),
            new City("بورسعيد", 31.2653, 32.3019, Tier.CITY, 9, new String[]{"بورسعيد", "الشرق", "المناخ", "الزهور"}),
            new City("الإسماعيلية", 30.5965, 32.2715, Tier.CITY, 8, new String[]{"الإسماعيلية", "الشيخ زايد", "فايد"}),
            new City("السويس", 29.9668, 32.5498, Tier.CITY, 8, new String[]{"السويس", "الأربعين", "عتاقة"}),
            new City("دمنهور", 31.0341, 30.4682, Tier.CITY, 6, new String[]{"دمنهور", "شبراخيت", "إيتاي البارود"}),
            new City("كفر الشيخ", 31.1107, 30.9388, Tier.CITY, 5, new String[]{"كفر الشيخ", "سخا", "قلين"}),
            new City("شبين الكوم", 30.5556, 31.0090, Tier.CITY, 6, new String[]{"شبين الكوم", "منوف", "سرس الليان"}),
            new City("بني سويف", 29.0744, 31.0979, Tier.CITY, 5, new String[]{"بني سويف", "الواسطى", "ببا"}),
            new City("الفيوم", 29.3084, 30.8428, Tier.CITY, 6, new String[]{"الفيوم", "سنورس", "إطسا"}),
            new City("المنيا", 28.1099, 30.7503, Tier.CITY, 6, new String[]{"المنيا", "سمالوط", "مطاي"}),
            new City("أسيوط", 27.1809, 31.1837, Tier.CITY, 8, new String[]{"أسيوط", "الوليدية", "أبنوب", "ديروط"}),
            new City("سوهاج", 26.5591, 31.6957, Tier.CITY, 6, new String[]{"سوهاج", "طهطا", "المنشأة"}),
            new City("قنا", 26.1551, 32.7160, Tier.CITY, 5, new String[]{"قنا", "قوص", "دشنا"}),
            new City("الأقصر", 25.6872, 32.6396, Tier.CITY, 6, new String[]{"الأقصر", "البياضية", "الطود"}),
            new City("أسوان", 24.0889, 32.8998, Tier.CITY, 5, new String[]{"أسوان", "كوم أمبو", "إدفو"}),
            new City("الغردقة", 27.2579, 33.8116, Tier.CITY, 6, new String[]{"الغردقة", "الدهار", "السقالة"}),
            new City("شرم الشيخ", 27.9158, 34.3300, Tier.CITY, 5, new String[]{"شرم الشيخ", "نبق", "الهضبة"}),

            new City("العاشر من رمضان", 30.3000, 31.7500, Tier.TOWN, 3, new String[]{"الحي الأول", "الحي الثالث", "الحي السابع"}),
            new City("مدينة السادات", 30.3600, 30.5200, Tier.TOWN, 2, new String[]{"الحي الأول", "الحي الثاني"}),
            new City("مرسى مطروح", 31.3543, 27.2373, Tier.TOWN, 3, new String[]{"مطروح", "العوامة", "الزهور"}),
            new City("ملوي", 27.7300, 30.8400, Tier.TOWN, 2, new String[]{"ملوي", "الأشمونين"}),
            new City("بني مزار", 28.5000, 30.8000, Tier.TOWN, 2, new String[]{"بني مزار", "بني عبيد"}),
            new City("طهطا", 26.7700, 31.5000, Tier.TOWN, 2, new String[]{"طهطا", "جهينة"}),
            new City("جرجا", 26.3400, 31.8900, Tier.TOWN, 2, new String[]{"جرجا", "البلينا"}),
            new City("نجع حمادي", 26.0500, 32.2400, Tier.TOWN, 2, new String[]{"نجع حمادي", "أبوتشت"}),
            new City("إسنا", 25.2900, 32.5500, Tier.TOWN, 2, new String[]{"إسنا", "أرمنت"}),
            new City("سفاجا", 26.7297, 33.9365, Tier.TOWN, 1, new String[]{"سفاجا", "الحمراوين"}),
            new City("مرسى علم", 25.0700, 34.9000, Tier.TOWN, 1, new String[]{"مرسى علم", "برنيس"}),
            new City("الخارجة", 25.4514, 30.5464, Tier.TOWN, 1, new String[]{"الخارجة", "الداخلة"}),
            new City("دهب", 28.5000, 34.5150, Tier.TOWN, 1, new String[]{"دهب"}),
            new City("نويبع", 29.0300, 34.6700, Tier.TOWN, 1, new String[]{"نويبع"}),
            new City("طور سيناء", 28.2400, 33.6200, Tier.TOWN, 1, new String[]{"طور سيناء"}),
            new City("السلوم", 31.5500, 25.1500, Tier.TOWN, 1, new String[]{"السلوم"}),
            new City("أبو سمبل", 22.3400, 31.6200, Tier.TOWN, 1, new String[]{"أبو سمبل"}),
            new City("رأس البر", 31.5200, 31.8400, Tier.TOWN, 1, new String[]{"رأس البر"}),
            new City("بلبيس", 30.4200, 31.5700, Tier.TOWN, 1, new String[]{"بلبيس"}),
            new City("منيا القمح", 30.5200, 31.3500, Tier.TOWN, 1, new String[]{"منيا القمح"}),
            new City("كفر الدوار", 31.1300, 30.1300, Tier.TOWN, 1, new String[]{"كفر الدوار"}),
            new City("دسوق", 31.1300, 30.6500, Tier.TOWN, 1, new String[]{"دسوق"}),
            new City("قويسنا", 30.5600, 31.1500, Tier.TOWN, 1, new String[]{"قويسنا"}),
            new City("أشمون", 30.3000, 31.0300, Tier.TOWN, 1, new String[]{"أشمون"}));

    /** One station each: the smallest places, at the smallest size. */
    private static final List<Village> VILLAGES = List.of(
            new Village("شنوان", "المنوفية", 30.5700, 31.0200),
            new Village("أبو المطامير", "البحيرة", 30.9100, 30.1700),
            new Village("حوش عيسى", "البحيرة", 30.9100, 30.2900),
            new Village("أبو حماد", "الشرقية", 30.5400, 31.6800),
            new Village("الإبراهيمية", "الشرقية", 30.6400, 31.6600),
            new Village("ديرب نجم", "الشرقية", 30.7500, 31.4500),
            new Village("كفر شكر", "القليوبية", 30.5600, 31.2700),
            new Village("طوخ", "القليوبية", 30.5000, 31.2000),
            new Village("زفتى", "الغربية", 30.7100, 31.2400),
            new Village("كفر الزيات", "الغربية", 30.8200, 30.8200),
            new Village("بسيون", "الغربية", 30.9500, 30.8900),
            new Village("ميت غمر", "الدقهلية", 30.7200, 31.2600),
            new Village("دكرنس", "الدقهلية", 31.0900, 31.6000),
            new Village("منية النصر", "الدقهلية", 31.1700, 31.6500),
            new Village("فوة", "كفر الشيخ", 31.2000, 30.5500),
            new Village("سيدي سالم", "كفر الشيخ", 31.2700, 30.7800),
            new Village("ناصر", "بني سويف", 29.1500, 31.1300),
            new Village("القوصية", "أسيوط", 27.4400, 30.8200),
            new Village("ساحل سليم", "أسيوط", 27.0900, 31.2900),
            new Village("المراغة", "سوهاج", 26.7000, 31.6000),
            new Village("البلينا", "سوهاج", 26.2300, 31.8300),
            new Village("أبوتشت", "قنا", 26.1400, 32.1400),
            new Village("فرشوط", "قنا", 26.1000, 32.2900),
            new Village("الطود", "الأقصر", 25.5700, 32.6700),
            new Village("أرمنت", "الأقصر", 25.6200, 32.7000),
            new Village("المنشأة", "سوهاج", 26.4800, 31.8000),
            new Village("سمالوط", "المنيا", 28.3100, 30.7200),
            new Village("مطاي", "المنيا", 28.4200, 30.7800),
            new Village("إطسا", "الفيوم", 29.2400, 30.7800),
            new Village("ببا", "بني سويف", 28.9300, 31.0400));

    /** The English name of each city in the table above. */
    private static final Map<String, String> CITY_EN = Map.ofEntries(
            Map.entry("القاهرة", "Cairo"), Map.entry("الجيزة", "Giza"),
            Map.entry("شبرا الخيمة", "Shubra El Kheima"), Map.entry("بنها", "Banha"),
            Map.entry("القناطر الخيرية", "Qanater El Khayreya"), Map.entry("الإسكندرية", "Alexandria"),
            Map.entry("طنطا", "Tanta"), Map.entry("المحلة الكبرى", "El Mahalla El Kubra"),
            Map.entry("المنصورة", "Mansoura"), Map.entry("الزقازيق", "Zagazig"),
            Map.entry("دمياط", "Damietta"), Map.entry("بورسعيد", "Port Said"),
            Map.entry("الإسماعيلية", "Ismailia"), Map.entry("السويس", "Suez"),
            Map.entry("دمنهور", "Damanhour"), Map.entry("كفر الشيخ", "Kafr El Sheikh"),
            Map.entry("شبين الكوم", "Shebin El Kom"), Map.entry("بني سويف", "Beni Suef"),
            Map.entry("الفيوم", "Fayoum"), Map.entry("المنيا", "Minya"),
            Map.entry("أسيوط", "Assiut"), Map.entry("سوهاج", "Sohag"),
            Map.entry("قنا", "Qena"), Map.entry("الأقصر", "Luxor"),
            Map.entry("أسوان", "Aswan"), Map.entry("الغردقة", "Hurghada"),
            Map.entry("شرم الشيخ", "Sharm El Sheikh"), Map.entry("العاشر من رمضان", "10th of Ramadan"),
            Map.entry("مدينة السادات", "Sadat City"), Map.entry("مرسى مطروح", "Marsa Matrouh"),
            Map.entry("ملوي", "Mallawi"), Map.entry("بني مزار", "Beni Mazar"),
            Map.entry("طهطا", "Tahta"), Map.entry("جرجا", "Girga"),
            Map.entry("نجع حمادي", "Nag Hammadi"), Map.entry("إسنا", "Esna"),
            Map.entry("سفاجا", "Safaga"), Map.entry("مرسى علم", "Marsa Alam"),
            Map.entry("الخارجة", "Kharga"), Map.entry("دهب", "Dahab"),
            Map.entry("نويبع", "Nuweiba"), Map.entry("طور سيناء", "Tor Sinai"),
            Map.entry("السلوم", "Sallum"), Map.entry("أبو سمبل", "Abu Simbel"),
            Map.entry("رأس البر", "Ras El Bar"), Map.entry("بلبيس", "Bilbeis"),
            Map.entry("منيا القمح", "Minya El Qamh"), Map.entry("كفر الدوار", "Kafr El Dawwar"),
            Map.entry("دسوق", "Desouk"), Map.entry("قويسنا", "Quesna"),
            Map.entry("أشمون", "Ashmoun"), Map.entry("المنوفية", "Menoufia"),
            Map.entry("البحيرة", "Beheira"), Map.entry("الشرقية", "Sharqia"),
            Map.entry("القليوبية", "Qalyubia"), Map.entry("الغربية", "Gharbia"),
            Map.entry("الدقهلية", "Dakahlia"));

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
        int madeStations = 0;
        int madeUnits = 0;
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
            madeUnits += insertUnits(key, stationId, plan.tier.units, madeUnits);
        }
        return Map.of("created", true, "stations", madeStations, "powerBanks", madeUnits, "key", key);
    }

    private int insertUnits(String key, Long stationId, int units, int offset) {
        List<Object[]> rows = new ArrayList<>(units);
        for (int i = 0; i < units; i++) {
            String serial = "SD-" + key.replaceAll("[^A-Za-z0-9]", "").toUpperCase() + "-"
                    + stationId + "-" + (i + 1);
            rows.add(new Object[]{serial, "PowerCore 10000", stationId, "AVAILABLE"});
        }
        jdbc.batchUpdate("INSERT INTO powerbanks (serial_number, model, station_id, status) VALUES (?, ?, ?, ?)", rows);
        return rows.size();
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
        for (Village village : VILLAGES) {
            String cityEn = english(village.city);
            plans.add(new Planned("محطة " + village.name, village.name + " - " + village.city,
                    village.city, "Station " + village.name + " - " + cityEn, village.name + ", " + cityEn,
                    village.lat, village.lng, Tier.VILLAGE));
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
