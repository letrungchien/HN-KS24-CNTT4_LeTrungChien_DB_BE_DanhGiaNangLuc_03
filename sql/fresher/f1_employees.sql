-- F1. Lệnh CREATE TABLE employees (xem đề). Chỉ tạo bảng employees, không sửa bảng có sẵn.
create table employees (
    id bigint not null auto_increment primary key,
    full_name varchar(100) not null ,
    email varchar(150) not null unique,
    role enum('CASHIER', 'MANAGER' , 'TECHNICIAN') not null,
    room_id bigint ,
    salary bigint not null check(salary > 4000000) ,
    hired_at date not null default current_timestamp,
    foreign key (room_id) references rooms(id)
);