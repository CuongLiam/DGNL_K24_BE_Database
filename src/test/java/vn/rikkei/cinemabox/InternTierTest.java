package vn.rikkei.cinemabox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class InternTierTest {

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
    void i1PhimTuoiLon() throws Exception {
        String sql = readSqlFile("sql/intern/i1_phim_tuoi_lon.sql");
        assertThat(sql).endsWith(";");
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql.substring(0, sql.length() - 1));

        assertThat(rows).hasSize(3);
        assertThat(rows.get(0).keySet().stream().map(String::toLowerCase).toList())
                .containsExactly("title", "age_rating", "duration_min");

        assertThat(rows).extracting(r -> r.get("title") != null ? r.get("title") : r.get("TITLE"))
                .containsExactly("Ngôi Nhà Trong Sương", "Hành Tinh Cát Đỏ", "Mật Mã Biển Đông");
        assertThat(rows).extracting(r -> r.get("age_rating") != null ? r.get("age_rating") : r.get("AGE_RATING"))
                .containsExactly("T18", "T16", "T16");
    }

    @Test
    void i2SuatPhimHanhDong() throws Exception {
        String sql = readSqlFile("sql/intern/i2_suat_phim_hanh_dong.sql");
        assertThat(sql).endsWith(";");
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql.substring(0, sql.length() - 1));

        assertThat(rows).hasSize(7);
        assertThat(rows.get(0).keySet().stream().map(String::toLowerCase).toList())
                .containsExactly("title", "room_name", "start_time");

        assertThat(rows).extracting(r -> r.get("title") != null ? r.get("title") : r.get("TITLE"))
                .containsExactly(
                        "Mật Mã Biển Đông",
                        "Biệt Đội Sấm Sét",
                        "Hành Tinh Cát Đỏ",
                        "Biệt Đội Sấm Sét",
                        "Cuộc Đua Cuối Cùng",
                        "Hành Tinh Cát Đỏ",
                        "Hành Tinh Cát Đỏ");
        assertThat(rows).extracting(r -> r.get("room_name") != null ? r.get("room_name") : r.get("ROOM_NAME"))
                .containsExactly(
                        "Phòng 2",
                        "Phòng IMAX",
                        "Phòng 1",
                        "Phòng IMAX",
                        "Phòng 1",
                        "Phòng IMAX",
                        "Phòng IMAX");
        assertThat(rows).extracting(r -> ((Timestamp) (r.get("start_time") != null ? r.get("start_time") : r.get("START_TIME"))).toLocalDateTime())
                .containsExactly(
                        LocalDateTime.of(2026, 12, 4, 17, 0, 0),
                        LocalDateTime.of(2026, 12, 4, 19, 0, 0),
                        LocalDateTime.of(2026, 12, 4, 20, 30, 0),
                        LocalDateTime.of(2026, 12, 5, 14, 0, 0),
                        LocalDateTime.of(2026, 12, 5, 19, 30, 0),
                        LocalDateTime.of(2026, 12, 5, 20, 0, 0),
                        LocalDateTime.of(2026, 12, 6, 20, 0, 0));
    }

    @Test
    void i3VeNgay0512() throws Exception {
        String sql = readSqlFile("sql/intern/i3_ve_ngay_05_12.sql");
        assertThat(sql).endsWith(";");
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql.substring(0, sql.length() - 1));

        assertThat(rows).hasSize(8);
        assertThat(rows.get(0).keySet().stream().map(String::toLowerCase).toList())
                .containsExactly("booking_id", "full_name", "title", "start_time", "quantity");

        assertThat(rows).extracting(r -> ((Number) (r.get("booking_id") != null ? r.get("booking_id") : r.get("BOOKING_ID"))).longValue())
                .containsExactly(13L, 2L, 12L, 5L, 6L, 9L, 7L, 14L);
    }

    @Test
    void getMovieShowtimesReturnsSortedDtoList() throws Exception {
        mvc.perform(get("/api/movies/1/showtimes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].roomName").value("Phòng IMAX"))
                .andExpect(jsonPath("$[0].startTime").value("2026-12-04T19:00:00"))
                .andExpect(jsonPath("$[0].price").value(120000))
                .andExpect(jsonPath("$[0].availableSeats").value(35))
                .andExpect(jsonPath("$[0].length()").value(5))
                .andExpect(jsonPath("$[1].id").value(4))
                .andExpect(jsonPath("$[1].roomName").value("Phòng IMAX"))
                .andExpect(jsonPath("$[1].startTime").value("2026-12-05T14:00:00"))
                .andExpect(jsonPath("$[1].price").value(120000))
                .andExpect(jsonPath("$[1].availableSeats").value(48));
    }

    @Test
    void getMovieShowtimesReturnsEmptyListWhenNoShowtimes() throws Exception {
        mvc.perform(get("/api/movies/9/showtimes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void getMovieShowtimesReturns404WhenMovieNotFound() throws Exception {
        mvc.perform(get("/api/movies/9999/showtimes"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("NOT_FOUND"))
                .andExpect(jsonPath("$.path").value("/api/movies/9999/showtimes"))
                .andExpect(jsonPath("$.details").isArray())
                .andExpect(jsonPath("$.details.length()").value(0));
    }

    @Test
    void getMovieShowtimesReturns400WhenIdInvalid() throws Exception {
        mvc.perform(get("/api/movies/abc/showtimes"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"))
                .andExpect(jsonPath("$.path").value("/api/movies/abc/showtimes"));
    }
}
