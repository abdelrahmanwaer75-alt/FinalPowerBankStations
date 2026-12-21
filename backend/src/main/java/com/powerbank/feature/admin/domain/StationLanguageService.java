package com.powerbank.feature.admin.domain;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import com.powerbank.feature.station.data.Station;

/**
 * The stations that were already on the site before the site spoke two languages.
 * Each one gets the side it was missing, written by hand rather than translated by
 * a machine, and only where the column is still empty, so running this twice
 * changes nothing and never overwrites an edit.
 */
@Service
public class StationLanguageService {

    /** name today, then both languages: name, address, city. */
    private record Text(String match, String nameAr, String nameEn,
                        String addressAr, String addressEn, String cityAr, String cityEn) {}

    private static final List<Text> EXISTING = List.of(
            new Text("Central Station", "المحطة المركزية", "Central Station",
                    "شارع طلعت حرب", "Talaat Harb St", "القاهرة", "Cairo"),
            new Text("Zamalek Cafe Corner", "ركن كافيه الزمالك", "Zamalek Cafe Corner",
                    "شارع 26 يوليو", "26th of July St", "القاهرة", "Cairo"),
            new Text("Nasr City Mall", "مول مدينة نصر", "Nasr City Mall",
                    "شارع عباس العقاد", "Abbas El Akkad St", "القاهرة", "Cairo"),
            new Text("Maadi Road 9", "المعادي شارع 9", "Maadi Road 9",
                    "شارع 9", "Road 9", "القاهرة", "Cairo"),
            new Text("Alamein Campus", "حرم العلمين", "Alamein Campus",
                    "جامعة العلمين الدولية", "Alamein International University",
                    "العلمين الجديدة", "New Alamein"),
            new Text("Marina Boardwalk", "ممشى مارينا", "Marina Boardwalk",
                    "مارينا 1", "Marina 1", "الساحل الشمالي", "North Coast"),
            new Text("Giza Pyramids Road", "شارع الهرم", "Giza Pyramids Road",
                    "شارع الهرم", "Pyramids Road", "الجيزة", "Giza"),
            new Text("Heliopolis Korba", "كوربا مصر الجديدة", "Heliopolis Korba",
                    "شارع كوربا", "Korba St", "القاهرة", "Cairo"),
            new Text("Sheikh Zayed Mall", "مول الشيخ زايد", "Sheikh Zayed Mall",
                    "مول مدينة الشيخ زايد", "Sheikh Zayed City Mall", "الجيزة", "Giza"),
            new Text("Old Station Closed", "المحطة القديمة (مغلقة)", "Old Station Closed",
                    "السوق القديم", "Old Market", "القاهرة", "Cairo"),
            new Text("مبني 8", "مبني 8", "Building 8",
                    "جامعة العلمين الدولية", "Alamein International University",
                    "العلمين", "Alamein"),
            new Text("الفلكي", "الفلكي", "Al Falky",
                    "شارع 4 متفرع من شارع 16 إصلاح أمام مصنع محمد الفقي",
                    "Street 4 off Street 16, Islah, in front of Mohamed El Feky factory",
                    "الاسكندرية", "Alexandria"),
            new Text("كوم الفرج", "كوم الفرج", "Kom El Farag",
                    "كوم الفرج سيتي مركز أبو المطامير", "Kom El Farag City, Abu El Matamir",
                    "البحيرة", "Beheira"),
            new Text("محطة السوق", "محطة السوق", "Market Station",
                    "شارع 10 السوق الفلكى", "Street 10, El Falky Market",
                    "الاسكندرية", "Alexandria"),
            new Text("المعدية", "المعدية", "El Maadiya",
                    "مدينة المعدية", "El Maadiya City", "البحيرة", "Beheira"),
            new Text("كلية الحاسبات مبني 10", "كلية الحاسبات مبني 10", "Faculty of Computers, Building 10",
                    "جامعة العلمين الدولية", "Alamein International University",
                    "العلمين", "Alamein"));

    private final JdbcTemplate jdbc;

    public StationLanguageService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Fills the missing language on the stations that were here before. */
    @Transactional
    public Map<String, Object> fillExisting() {
        int touched = 0;
        List<String> notFound = new java.util.ArrayList<>();
        for (Text text : EXISTING) {
            int rows = jdbc.update(
                    "UPDATE stations SET "
                            + "name_ar = COALESCE(name_ar, ?), name_en = COALESCE(name_en, ?), "
                            + "address_ar = COALESCE(address_ar, ?), address_en = COALESCE(address_en, ?), "
                            + "city_ar = COALESCE(city_ar, ?), city_en = COALESCE(city_en, ?) "
                            + "WHERE name = ?",
                    text.nameAr(), text.nameEn(), text.addressAr(), text.addressEn(),
                    text.cityAr(), text.cityEn(), text.match());
            if (rows == 0) {
                notFound.add(text.match());
            } else {
                touched += rows;
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("stationsUpdated", touched);
        result.put("notFound", notFound);
        return result;
    }

    /** How many stations are still missing one of the two languages. */
    public Map<String, Object> coverage() {
        Integer missing = jdbc.queryForObject(
                "SELECT COUNT(*) FROM stations WHERE name_ar IS NULL OR name_en IS NULL", Integer.class);
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM stations", Integer.class);
        return Map.of("stations", total == null ? 0 : total, "missingALanguage", missing == null ? 0 : missing);
    }
}
