package com.kyro.web.helper;

import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

@Component("fmt")
public class FormatHelper {

    private static final DateTimeFormatter DT_FORMATTER = DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm", Locale.ENGLISH);
    private static final DateTimeFormatter D_FORMATTER = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH);

    public String dt(OffsetDateTime odt) {
        if (odt == null) return "";
        return odt.withOffsetSameInstant(ZoneOffset.UTC).format(DT_FORMATTER);
    }

    public String d(OffsetDateTime odt) {
        if (odt == null) return "";
        return odt.withOffsetSameInstant(ZoneOffset.UTC).format(D_FORMATTER);
    }
}
