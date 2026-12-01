package vn.rikkei.cinemabox;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import vn.rikkei.cinemabox.showtime.Room;
import vn.rikkei.cinemabox.showtime.RoomRepository;

@SpringBootTest
@AutoConfigureMockMvc
class Phase1SqlAndApiTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private RoomRepository roomRepository;

    private String readSql(String relativePath) throws Exception {
        return Files.readString(Path.of(relativePath), StandardCharsets.UTF_8);
    }

    @Test
    void sqlI1_I2_I3_chayDungTrenDuLieuMau() throws Exception {
        // I1: phim tháng 11/2026 sắp xếp release_date ASC, title ASC
        List<Map<String, Object>> i1 = jdbcTemplate.queryForList(readSql("sql/intern/i1_phim_thang_11.sql"));
        assertEquals(3, i1.size());
        assertEquals(List.of("Chú Mèo Phi Hành Gia", "Biệt Đội Sấm Sét", "Ngôi Nhà Trong Sương"),
                i1.stream().map(r -> r.get("TITLE").toString()).toList());

        // I2: suất chiếu từ 18:00 trở đi của mọi ngày, còn ghế
        List<Map<String, Object>> i2 = jdbcTemplate.queryForList(readSql("sql/intern/i2_suat_buoi_toi.sql"));
        assertEquals(6, i2.size());
        assertTrue(i2.get(0).containsKey("ROOM_NAME"));

        // I3: vé CONFIRMED của khách GOLD, sắp xếp total_amount DESC, booking_id ASC
        List<Map<String, Object>> i3 = jdbcTemplate.queryForList(readSql("sql/intern/i3_ve_khach_gold.sql"));
        assertEquals(6, i3.size());
        assertTrue(i3.get(0).containsKey("BOOKING_ID"));
        assertEquals(540000L, ((Number) i3.get(0).get("TOTAL_AMOUNT")).longValue());
    }

    @Test
    void sqlF1_employees_taoBangVaChanDuLieuSai() throws Exception {
        jdbcTemplate.execute("DROP TABLE IF EXISTS employees");
        try {
            jdbcTemplate.execute(readSql("sql/fresher/f1_employees.sql"));

            // Chèn hợp lệ: room_id = NULL, salary đúng biên 4.000.000, không truyền hired_at
            jdbcTemplate.update(
                    "INSERT INTO employees (full_name, email, role, room_id, salary) VALUES (?, ?, ?, ?, ?)",
                    "Nguyen Van A", "nva@cinemabox.vn", "CASHIER", null, 4000000L);
            Map<String, Object> emp = jdbcTemplate.queryForMap(
                    "SELECT id, hired_at, room_id FROM employees WHERE email = 'nva@cinemabox.vn'");
            assertNotNull(emp.get("ID"));
            assertNotNull(emp.get("HIRED_AT"));

            // Chặn trùng email
            assertThrows(DataAccessException.class, () -> jdbcTemplate.update(
                    "INSERT INTO employees (full_name, email, role, room_id, salary) VALUES (?, ?, ?, ?, ?)",
                    "Nguyen Van B", "nva@cinemabox.vn", "MANAGER", 1L, 5000000L));

            // Chặn room_id không tồn tại
            assertThrows(DataAccessException.class, () -> jdbcTemplate.update(
                    "INSERT INTO employees (full_name, email, role, room_id, salary) VALUES (?, ?, ?, ?, ?)",
                    "Nguyen Van C", "nvc@cinemabox.vn", "TECHNICIAN", 9999L, 5000000L));

            // Chặn role lạ
            assertThrows(DataAccessException.class, () -> jdbcTemplate.update(
                    "INSERT INTO employees (full_name, email, role, room_id, salary) VALUES (?, ?, ?, ?, ?)",
                    "Nguyen Van D", "nvd@cinemabox.vn", "ADMIN", 1L, 5000000L));

            // Chặn salary < 4.000.000
            assertThrows(DataAccessException.class, () -> jdbcTemplate.update(
                    "INSERT INTO employees (full_name, email, role, room_id, salary) VALUES (?, ?, ?, ?, ?)",
                    "Nguyen Van E", "nve@cinemabox.vn", "CASHIER", 1L, 3999999L));

            // Chặn NULL ở cột bắt buộc
            assertThrows(DataAccessException.class, () -> jdbcTemplate.update(
                    "INSERT INTO employees (full_name, email, role, room_id, salary) VALUES (?, ?, ?, ?, ?)",
                    null, "nvf@cinemabox.vn", "CASHIER", 1L, 5000000L));
        } finally {
            jdbcTemplate.execute("DROP TABLE IF EXISTS employees");
        }
    }

    @Test
    void sqlF2_F3_thongKeDung() throws Exception {
        // F2: đủ 5 thể loại trong bảng movies, mỗi phim đếm 1 lần, chỉ vé CONFIRMED
        List<Map<String, Object>> f2 = jdbcTemplate.queryForList(readSql("sql/fresher/f2_ve_theo_the_loai.sql"));
        assertEquals(5, f2.size());
        Map<String, Object> action = f2.get(0);
        assertEquals("ACTION", action.get("GENRE"));
        assertEquals(4L, ((Number) action.get("SO_PHIM")).longValue());
        assertEquals(23L, ((Number) action.get("SO_VE")).longValue());

        // F3: khách có tổng vé CONFIRMED >= 6 (gồm cả khách đúng bằng 6)
        List<Map<String, Object>> f3 = jdbcTemplate.queryForList(readSql("sql/fresher/f3_khach_mua_nhieu.sql"));
        assertEquals(3, f3.size());
        assertEquals("binh.tran@example.com", f3.get(0).get("EMAIL"));
        assertEquals(8L, ((Number) f3.get(0).get("TONG_VE")).longValue());
        assertEquals("duc.hoang@example.com", f3.get(1).get("EMAIL"));
        assertEquals("ha.vu@example.com", f3.get(2).get("EMAIL"));
    }

    @Test
    void roomApi_coSuatChieu_khongCoSuatChieu_va404() throws Exception {
        mvc.perform(get("/api/rooms/4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(4))
                .andExpect(jsonPath("$.name").value("Phòng IMAX"))
                .andExpect(jsonPath("$.totalSeats").value(150))
                .andExpect(jsonPath("$.showtimeCount").value(4));

        Room emptyRoom = new Room();
        emptyRoom.setName("Phòng Trống Test");
        emptyRoom.setTotalSeats(50);
        Room savedRoom = roomRepository.save(emptyRoom);
        try {
            mvc.perform(get("/api/rooms/" + savedRoom.getId()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.showtimeCount").value(0));
        } finally {
            roomRepository.deleteById(savedRoom.getId());
        }

        mvc.perform(get("/api/rooms/9999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    @Test
    void customerApi_taoXemPhanTrangValidationVaLoi() throws Exception {
        // Tạo khách hàng hợp lệ, không gửi memberLevel -> mặc định STANDARD
        String createBody = """
                {
                  "fullName": "  Trần Thị Thu  ",
                  "email": "thu.test.api@example.com",
                  "phone": "0912345678"
                }
                """;
        String createdJson = mvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fullName").value("Trần Thị Thu"))
                .andExpect(jsonPath("$.email").value("thu.test.api@example.com"))
                .andExpect(jsonPath("$.memberLevel").value("STANDARD"))
                .andReturn().getResponse().getContentAsString();

        // Trùng email -> 409 CONFLICT
        mvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("CONFLICT"));

        // Validation sai: fullName sau trim < 2 ký tự, email sai, phone sai, memberLevel lạ -> 400 VALIDATION_FAILED
        String invalidBody = """
                {
                  "fullName": "  A  ",
                  "email": "khong-phai-email",
                  "phone": "12345",
                  "memberLevel": "DIAMOND"
                }
                """;
        mvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details[*].field", hasItem("fullName")))
                .andExpect(jsonPath("$.details[*].field", hasItem("email")))
                .andExpect(jsonPath("$.details[*].field", hasItem("phone")))
                .andExpect(jsonPath("$.details[*].field", hasItem("memberLevel")));

        // JSON hỏng -> 400 BAD_REQUEST
        mvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{bad-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));

        // Phân trang mặc định, vượt trang, tham số sai
        mvc.perform(get("/api/customers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(8))
                .andExpect(jsonPath("$.content[0].email").value("an.nguyen@example.com"));

        mvc.perform(get("/api/customers?page=99&size=8"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)));

        mvc.perform(get("/api/customers?page=-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));

        mvc.perform(get("/api/customers?size=31"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));

        mvc.perform(get("/api/customers?page=abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));

        // 404 khi id không tồn tại
        mvc.perform(get("/api/customers/9999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));

        // Dọn dữ liệu customer vừa tạo
        jdbcTemplate.update("DELETE FROM customers WHERE email = 'thu.test.api@example.com'");
    }
}

