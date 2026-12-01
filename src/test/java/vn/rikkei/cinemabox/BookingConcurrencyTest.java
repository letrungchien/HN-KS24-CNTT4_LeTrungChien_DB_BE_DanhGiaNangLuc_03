package vn.rikkei.cinemabox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import vn.rikkei.cinemabox.booking.BookingRepository;
import vn.rikkei.cinemabox.movie.Movie;
import vn.rikkei.cinemabox.movie.MovieRepository;
import vn.rikkei.cinemabox.showtime.Room;
import vn.rikkei.cinemabox.showtime.RoomRepository;
import vn.rikkei.cinemabox.showtime.Showtime;
import vn.rikkei.cinemabox.showtime.ShowtimeRepository;

@SpringBootTest
@AutoConfigureMockMvc
class BookingConcurrencyTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ShowtimeRepository showtimeRepository;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private MovieRepository movieRepository;

    @Autowired
    private RoomRepository roomRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Showtime createTestShowtime(long price, int seats) {
        Movie movie = movieRepository.findById(1L).orElseThrow();
        Room room = roomRepository.findById(1L).orElseThrow();
        Showtime s = new Showtime();
        s.setMovie(movie);
        s.setRoom(room);
        s.setStartTime(LocalDateTime.of(2026, 12, 20, 20, 0));
        s.setPrice(price);
        s.setAvailableSeats(seats);
        return showtimeRepository.save(s);
    }

    private void cleanupShowtime(Long showtimeId) {
        jdbcTemplate.update("DELETE FROM bookings WHERE showtime_id = ?", showtimeId);
        jdbcTemplate.update("DELETE FROM showtimes WHERE id = ?", showtimeId);
    }

    @Test
    void datVeThanhCong_giamGiaGold_vaHuyVeTraLaiGhe() throws Exception {
        Showtime showtime = createTestShowtime(100_000L, 10);
        try {
            // Khách id=1 là GOLD -> 2 vé * 100.000 * 80% = 160.000
            String body = String.format(
                    "{\"customerId\": 1, \"showtimeId\": %d, \"quantity\": 2}", showtime.getId());
            MvcResult res = mvc.perform(post("/api/bookings")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.totalAmount").value(160000))
                    .andExpect(jsonPath("$.status").value("CONFIRMED"))
                    .andExpect(jsonPath("$.paymentRef").isNotEmpty())
                    .andReturn();

            assertEquals(8, showtimeRepository.findById(showtime.getId()).orElseThrow().getAvailableSeats());

            JsonNode node = objectMapper.readTree(res.getResponse().getContentAsString());
            long bookingId = node.get("id").asLong();

            // Huỷ vé -> trả lại 2 ghế, status = CANCELLED
            mvc.perform(post("/api/bookings/" + bookingId + "/cancel"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("CANCELLED"));

            assertEquals(10, showtimeRepository.findById(showtime.getId()).orElseThrow().getAvailableSeats());

            // Huỷ lại lần 2 -> 409 INVALID_STATE
            mvc.perform(post("/api/bookings/" + bookingId + "/cancel"))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.error").value("INVALID_STATE"));

            // Huỷ vé không tồn tại -> 404 NOT_FOUND
            mvc.perform(post("/api/bookings/999999/cancel"))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.error").value("NOT_FOUND"));
        } finally {
            cleanupShowtime(showtime.getId());
        }
    }

    @Test
    void thanhToanBiTuChoi_tra402VaHoanTacDuLieu() throws Exception {
        // Giá 250.000đ, khách id=2 (STANDARD), đặt 5 vé -> 1.250.000đ > 1.000.000đ -> bị từ chối
        Showtime showtime = createTestShowtime(250_000L, 10);
        try {
            long bookingsBefore = bookingRepository.count();
            String body = String.format(
                    "{\"customerId\": 2, \"showtimeId\": %d, \"quantity\": 5}", showtime.getId());

            mvc.perform(post("/api/bookings")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isPaymentRequired())
                    .andExpect(jsonPath("$.status").value(402))
                    .andExpect(jsonPath("$.error").value("PAYMENT_FAILED"));

            // Kiểm tra rollback: ghế còn nguyên 10, không có booking mới nào
            assertEquals(10, showtimeRepository.findById(showtime.getId()).orElseThrow().getAvailableSeats());
            assertEquals(bookingsBefore, bookingRepository.count());
        } finally {
            cleanupShowtime(showtime.getId());
        }
    }

    @Test
    void rangBuocDbChanAvailableSeatsAm() {
        Showtime showtime = createTestShowtime(100_000L, 5);
        try {
            assertThrows(DataAccessException.class, () ->
                    jdbcTemplate.update("UPDATE showtimes SET available_seats = -1 WHERE id = ?", showtime.getId()));
        } finally {
            cleanupShowtime(showtime.getId());
        }
    }

    @Test
    void datVeDongThoi_khongBanVuotGhe_vaKhongTuChoiNham() throws Exception {
        // 8 ghế trống, 10 luồng đồng thời mỗi luồng đặt 2 vé -> đúng 4 thành công (201), 6 bị 409 NOT_ENOUGH_SEATS
        Showtime showtime = createTestShowtime(100_000L, 8);
        ExecutorService pool = Executors.newFixedThreadPool(10);
        try {
            CountDownLatch ready = new CountDownLatch(10);
            CountDownLatch start = new CountDownLatch(1);
            List<Future<Integer>> futures = new ArrayList<>();

            String body = String.format(
                    "{\"customerId\": 2, \"showtimeId\": %d, \"quantity\": 2}", showtime.getId());

            for (int i = 0; i < 10; i++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    return mvc.perform(post("/api/bookings")
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(body))
                            .andReturn().getResponse().getStatus();
                }));
            }

            ready.await();
            start.countDown();

            int createdCount = 0;
            int conflictCount = 0;
            for (Future<Integer> f : futures) {
                int code = f.get();
                if (code == 201) {
                    createdCount++;
                } else if (code == 409) {
                    conflictCount++;
                }
            }

            assertEquals(4, createdCount);
            assertEquals(6, conflictCount);
            assertEquals(0, showtimeRepository.findById(showtime.getId()).orElseThrow().getAvailableSeats());

            Integer confirmedQty = jdbcTemplate.queryForObject(
                    "SELECT COALESCE(SUM(quantity), 0) FROM bookings WHERE showtime_id = ? AND status = 'CONFIRMED'",
                    Integer.class, showtime.getId());
            assertEquals(8, confirmedQty);
        } finally {
            pool.shutdownNow();
            cleanupShowtime(showtime.getId());
        }
    }

    @Test
    void datVeDongThoiLanThanhToanLoi_duLieuVaMaTraVeVanDung() throws Exception {
        // Suất giá 250.000đ, còn 6 ghế:
        // - 3 luồng đặt 2 vé (500.000đ -> hợp lệ, tổng 6 ghế)
        // - 3 luồng đặt 5 vé khách STANDARD (1.250.000đ -> 402 PAYMENT_FAILED nếu còn >= 5 ghế, hoặc 409 nếu còn < 5 ghế)
        Showtime showtime = createTestShowtime(250_000L, 6);
        ExecutorService pool = Executors.newFixedThreadPool(6);
        try {
            CountDownLatch ready = new CountDownLatch(6);
            CountDownLatch start = new CountDownLatch(1);
            List<Future<Integer>> futures = new ArrayList<>();

            String okBody = String.format(
                    "{\"customerId\": 2, \"showtimeId\": %d, \"quantity\": 2}", showtime.getId());
            String failPayBody = String.format(
                    "{\"customerId\": 2, \"showtimeId\": %d, \"quantity\": 5}", showtime.getId());

            for (int i = 0; i < 6; i++) {
                String payload = (i % 2 == 0) ? okBody : failPayBody;
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    return mvc.perform(post("/api/bookings")
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(payload))
                            .andReturn().getResponse().getStatus();
                }));
            }

            ready.await();
            start.countDown();

            int createdCount = 0;
            for (Future<Integer> f : futures) {
                int code = f.get();
                assertTrue(code == 201 || code == 402 || code == 409, "Mã HTTP không hợp lệ: " + code);
                if (code == 201) {
                    createdCount++;
                }
            }

            // Cả 3 request hợp lệ (2 vé * 3 = 6 ghế) đều phải đặt thành công
            assertEquals(3, createdCount);

            int seatsLeft = showtimeRepository.findById(showtime.getId()).orElseThrow().getAvailableSeats();
            Integer confirmedQty = jdbcTemplate.queryForObject(
                    "SELECT COALESCE(SUM(quantity), 0) FROM bookings WHERE showtime_id = ? AND status = 'CONFIRMED'",
                    Integer.class, showtime.getId());
            Integer nullRefCount = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM bookings WHERE showtime_id = ? AND status = 'CONFIRMED' AND payment_ref IS NULL",
                    Integer.class, showtime.getId());

            assertEquals(0, seatsLeft);
            assertEquals(6, confirmedQty);
            assertEquals(6, seatsLeft + confirmedQty);
            assertEquals(0, nullRefCount);
            assertNotNull(confirmedQty);
        } finally {
            pool.shutdownNow();
            cleanupShowtime(showtime.getId());
        }
    }
}

