-- I3. Vé đã xác nhận của khách GOLD (xem đề). Viết MỘT câu SELECT bên dưới, kết thúc bằng dấu ;
SELECT b.id AS booking_id, c.full_name, m.title, b.total_amount
FROM bookings b
JOIN customers c ON b.customer_id = c.id
JOIN showtimes s ON b.showtime_id = s.id
JOIN movies m ON s.movie_id = m.id
WHERE b.status = 'CONFIRMED' AND c.member_level = 'GOLD'
ORDER BY b.total_amount DESC, booking_id ASC;
