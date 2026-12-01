-- I1. Phim khởi chiếu trong tháng 11/2026 (xem đề). Viết MỘT câu SELECT bên dưới, kết thúc bằng dấu ;
SELECT title, genre, release_date
FROM movies
WHERE release_date >= '2026-11-01' AND release_date <= '2026-11-30'
ORDER BY release_date ASC, title ASC;
