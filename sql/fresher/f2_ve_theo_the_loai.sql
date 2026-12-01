-- F2. Số phim và số vé theo thể loại (xem đề). Viết MỘT câu SELECT bên dưới, kết thúc bằng dấu ;
select m.genre,count(m.genre) as so_phim , sum(b.quantity) as so_ve
from movies m
join showtimes s on s.movie_id = m.id
join bookings b on b.showtime_id =s.id
where b.status ='CONFIRMED'
group by m.genre , b.quantity
order by so_ve desc,m.genre asc