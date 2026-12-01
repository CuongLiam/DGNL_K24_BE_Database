package vn.rikkei.cinemabox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class FresherTierTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String readSqlFile(String relativePath) throws Exception {
        String content = Files.readString(Path.of(relativePath), StandardCharsets.UTF_8);
        return content.lines()
                .filter(line -> !line.stripLeading().startsWith("--"))
                .reduce("", (a, b) -> a + "\n" + b)
                .trim();
    }

    @Test
    void f1RefundsTableAndConstraints() throws Exception {
        String ddl = readSqlFile("sql/fresher/f1_refunds.sql");
        assertThat(ddl).endsWith(";");
        jdbcTemplate.execute("DROP TABLE IF EXISTS refunds");
        jdbcTemplate.execute(ddl.substring(0, ddl.length() - 1));

        jdbcTemplate.update("INSERT INTO refunds (booking_id, amount, reason) VALUES (1, 100000, 'Khách bận việc')");
        Map<String, Object> row = jdbcTemplate.queryForMap("SELECT * FROM refunds WHERE booking_id = 1");
        assertThat(row.get("status") != null ? row.get("status") : row.get("STATUS")).isEqualTo("PENDING");
        assertThat(row.get("created_at") != null ? row.get("created_at") : row.get("CREATED_AT")).isNotNull();

        jdbcTemplate.update("INSERT INTO refunds (booking_id, amount, reason, status) VALUES (2, 50000, 'Đổi suất', 'APPROVED')");
        jdbcTemplate.update("INSERT INTO refunds (booking_id, amount, reason, status) VALUES (3, 50000, 'Quá hạn', 'REJECTED')");

        // Duplicate booking_id
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO refunds (booking_id, amount, reason) VALUES (1, 50000, 'Trùng')"))
                .isInstanceOf(DataAccessException.class);
        // Non-existent booking_id
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO refunds (booking_id, amount, reason) VALUES (99999, 50000, 'Không tồn tại')"))
                .isInstanceOf(DataAccessException.class);
        // Null booking_id
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO refunds (booking_id, amount, reason) VALUES (NULL, 50000, 'Null')"))
                .isInstanceOf(DataAccessException.class);
        // amount <= 0
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO refunds (booking_id, amount, reason) VALUES (4, 0, 'Zero')"))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO refunds (booking_id, amount, reason) VALUES (4, -100, 'Negative')"))
                .isInstanceOf(DataAccessException.class);
        // reason null or > 200 chars
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO refunds (booking_id, amount, reason) VALUES (4, 50000, NULL)"))
                .isInstanceOf(DataAccessException.class);
        String longReason = "a".repeat(201);
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO refunds (booking_id, amount, reason) VALUES (4, 50000, ?)", longReason))
                .isInstanceOf(DataAccessException.class);
        // invalid status or null status
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO refunds (booking_id, amount, reason, status) VALUES (4, 50000, 'Test', 'DONE')"))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO refunds (booking_id, amount, reason, status) VALUES (4, 50000, 'Test', NULL)"))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void f2DoanhThuTheoNgay() throws Exception {
        String sql = readSqlFile("sql/fresher/f2_doanh_thu_theo_ngay.sql");
        assertThat(sql).endsWith(";");
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql.substring(0, sql.length() - 1));

        assertThat(rows).hasSize(3);
        assertThat(rows.get(0).keySet().stream().map(String::toLowerCase).toList())
                .containsExactly("ngay", "so_luot_dat", "doanh_thu");

        Object firstNgay = rows.get(0).get("ngay") != null ? rows.get(0).get("ngay") : rows.get(0).get("NGAY");
        assertThat(firstNgay).isInstanceOf(Date.class);

        assertThat(rows).extracting(r -> ((Date) (r.get("ngay") != null ? r.get("ngay") : r.get("NGAY"))).toLocalDate())
                .containsExactly(
                        LocalDate.of(2026, 12, 4),
                        LocalDate.of(2026, 12, 5),
                        LocalDate.of(2026, 12, 6));
        assertThat(rows).extracting(r -> ((Number) (r.get("so_luot_dat") != null ? r.get("so_luot_dat") : r.get("SO_LUOT_DAT"))).longValue())
                .containsExactly(4L, 8L, 1L);
        assertThat(rows).extracting(r -> ((Number) (r.get("doanh_thu") != null ? r.get("doanh_thu") : r.get("DOANH_THU"))).longValue())
                .containsExactly(1331000L, 1709500L, 170000L);
    }

    @Test
    void f3PhongNhieuSuat() throws Exception {
        jdbcTemplate.update("INSERT INTO rooms (name, total_seats) VALUES ('Phòng VIP', 40)");
        Long vipRoomId = jdbcTemplate.queryForObject("SELECT id FROM rooms WHERE name = 'Phòng VIP'", Long.class);
        jdbcTemplate.update(
                "INSERT INTO showtimes (movie_id, room_id, start_time, price, available_seats) VALUES (1, ?, '2026-12-07 10:00:00', 100000, 30)",
                vipRoomId);

        String sql = readSqlFile("sql/fresher/f3_phong_nhieu_suat.sql");
        assertThat(sql).endsWith(";");
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql.substring(0, sql.length() - 1));

        assertThat(rows).hasSize(4);
        assertThat(rows.get(0).keySet().stream().map(String::toLowerCase).toList())
                .containsExactly("room_name", "so_suat", "tong_ghe_trong");

        assertThat(rows).extracting(r -> r.get("room_name") != null ? r.get("room_name") : r.get("ROOM_NAME"))
                .containsExactly("Phòng 1", "Phòng IMAX", "Phòng 2", "Phòng 3");
        assertThat(rows).extracting(r -> ((Number) (r.get("so_suat") != null ? r.get("so_suat") : r.get("SO_SUAT"))).longValue())
                .containsExactly(4L, 4L, 3L, 3L);
        assertThat(rows).extracting(r -> ((Number) (r.get("tong_ghe_trong") != null ? r.get("tong_ghe_trong") : r.get("TONG_GHE_TRONG"))).longValue())
                .containsExactly(199L, 148L, 125L, 80L);
    }

    @Test
    void createCustomerSuccessWithDefaultsAndAllFields() throws Exception {
        mvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Trần Thị Thu",
                                  "email": "thu.tran@example.com"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(9))
                .andExpect(jsonPath("$.fullName").value("Trần Thị Thu"))
                .andExpect(jsonPath("$.email").value("thu.tran@example.com"))
                .andExpect(jsonPath("$.phone").doesNotExist())
                .andExpect(jsonPath("$.memberLevel").value("STANDARD"))
                .andExpect(jsonPath("$.createdAt").value(matchesPattern("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}")));

        mvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Lê Minh Tâm",
                                  "email": "tam.le@example.com",
                                  "phone": "0387654321",
                                  "memberLevel": "GOLD"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.phone").value("0387654321"))
                .andExpect(jsonPath("$.memberLevel").value("GOLD"));
    }

    @Test
    void createCustomerValidationFailuresReturn400WithDetails() throws Exception {
        mvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "   ",
                                  "email": "not-an-email",
                                  "phone": "0123456789",
                                  "memberLevel": "PLATINUM"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.path").value("/api/customers"))
                .andExpect(jsonPath("$.details[*].field",
                        containsInAnyOrder("fullName", "email", "phone", "memberLevel")));

        Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM customers", Long.class);
        assertThat(count).isEqualTo(8L);
    }

    @Test
    void createCustomerDuplicateEmailReturns409Conflict() throws Exception {
        mvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Trùng Email",
                                  "email": "AN.NGUYEN@example.com"
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("CONFLICT"))
                .andExpect(jsonPath("$.path").value("/api/customers"));

        Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM customers", Long.class);
        assertThat(count).isEqualTo(8L);
    }

    @Test
    void createCustomerMalformedJsonReturns400BadRequest() throws Exception {
        mvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"))
                .andExpect(jsonPath("$.path").value("/api/customers"));
    }

    @Test
    void getCustomerByIdSuccessAnd404() throws Exception {
        mvc.perform(get("/api/customers/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.fullName").value("Nguyễn Văn An"))
                .andExpect(jsonPath("$.memberLevel").value("GOLD"))
                .andExpect(jsonPath("$.createdAt").value("2026-06-01T09:00:00"));

        mvc.perform(get("/api/customers/9999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("NOT_FOUND"))
                .andExpect(jsonPath("$.path").value("/api/customers/9999"));
    }

    @Test
    void listCustomersPaginationFilterAndBadRequests() throws Exception {
        mvc.perform(get("/api/customers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(6))
                .andExpect(jsonPath("$.totalElements").value(8))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content.length()").value(6))
                .andExpect(jsonPath("$.content[0].id").value(1))
                .andExpect(jsonPath("$.content[5].id").value(6));

        mvc.perform(get("/api/customers?page=0&size=6&memberLevel=GOLD"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(6))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.content.length()").value(3))
                .andExpect(jsonPath("$.content[0].id").value(1))
                .andExpect(jsonPath("$.content[1].id").value(3))
                .andExpect(jsonPath("$.content[2].id").value(6));

        mvc.perform(get("/api/customers?page=5&size=6"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(5))
                .andExpect(jsonPath("$.totalElements").value(8))
                .andExpect(jsonPath("$.content.length()").value(0));

        for (String badUrl : List.of(
                "/api/customers?page=-1",
                "/api/customers?size=0",
                "/api/customers?size=26",
                "/api/customers?page=abc",
                "/api/customers?size=xyz",
                "/api/customers?memberLevel=VIP",
                "/api/customers?memberLevel=")) {
            mvc.perform(get(badUrl))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
        }
    }
}
