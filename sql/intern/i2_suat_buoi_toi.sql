-- I2. Suất chiếu buổi tối còn ghế (xem đề). Viết MỘT câu SELECT bên dưới, kết thúc bằng dấu ;
select  m.title , r.room_name , s.start_time, s.available_seats
from showtimes s
join movies m on s.movie_id =m.id
join rooms r on s.room_id =r.id
where s.start_time >='2026-12-04 18:00:00' and s.start_time <'2026-12-05 00:00:00'
order by s.start_time asc,r.room_name asc