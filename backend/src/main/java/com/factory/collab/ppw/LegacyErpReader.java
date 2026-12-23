package com.factory.collab.ppw;

import com.factory.collab.ppw.PpwDtos.ErpLine;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.List;
import java.util.Properties;

/**
 * Reads the old ERP. It only ever runs the one SELECT in legacy/ppw_open_orders.sql.
 * The connection is deliberately not a DataSource bean: Spring Boot would then stop configuring the app's own MySQL.
 */
@Component
public class LegacyErpReader {
    private static final int QUERY_TIMEOUT_SECONDS = 120;

    private final LegacyErpProperties properties;
    private final String sql;

    public LegacyErpReader(LegacyErpProperties properties) {
        this.properties = properties;
        try {
            this.sql = new ClassPathResource("legacy/ppw_open_orders.sql").getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public List<ErpLine> openOrderLines() {
        DriverManagerDataSource ds = new DriverManagerDataSource(properties.url(), properties.username(), properties.password());
        Properties connection = new Properties();
        connection.setProperty("loginTimeout", "15");
        ds.setConnectionProperties(connection);
        JdbcTemplate jdbc = new JdbcTemplate(ds);
        jdbc.setQueryTimeout(QUERY_TIMEOUT_SECONDS);
        return jdbc.query(sql, (rs, i) -> line(rs), Date.valueOf(LocalDate.now().minusDays(properties.sinceDays())));
    }

    static ErpLine line(ResultSet rs) throws SQLException {
        return new ErpLine(text(rs, "source_key", 32), text(rs, "order_no", 40), date(rs, "order_date"),
                text(rs, "customer", 200), text(rs, "customer_item", 255), text(rs, "product_code", 60),
                text(rs, "description", 500), text(rs, "salesperson", 100), number(rs, "quantity"),
                date(rs, "due_date"), number(rs, "produced_qty"), rs.getInt("work_orders") > 0,
                rs.getInt("open_work_orders"), date(rs, "packaging_entered"), date(rs, "bare_lamp_entered"));
    }

    private static String text(ResultSet rs, String column, int max) throws SQLException {
        String value = rs.getString(column);
        if (value == null || value.isBlank()) return null;
        value = value.trim();
        return value.length() > max ? value.substring(0, max) : value;
    }

    private static LocalDate date(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toLocalDateTime().toLocalDate();
    }

    private static BigDecimal number(ResultSet rs, String column) throws SQLException {
        // The ERP stores quantities as float; valueOf keeps the short decimal form.
        double value = rs.getDouble(column);
        return BigDecimal.valueOf(value);
    }
}
