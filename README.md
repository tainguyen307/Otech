# Otech

Otech là ứng dụng cộng đồng và mua bán hàng hóa đã qua sử dụng. Repository gồm giao diện React/Vite và REST API xây dựng bằng Spring Boot.

## Tính năng

- Đăng ký tài khoản, xác minh email, đăng nhập và khôi phục mật khẩu.
- Đăng, sửa và ẩn bài viết ở homepage; đính kèm ảnh, like/unlike, bình luận, trả lời và chia sẻ bài viết.
- Xem bảng tin công khai; khách chỉ xem, còn thao tác đăng và tương tác yêu cầu đăng nhập.
- Cập nhật hồ sơ, đổi mật khẩu và tải ảnh đại diện.
- Mở hồ sơ công khai từ avatar bài đăng, xem bài viết và theo dõi hoặc nhắn tin cho thành viên.
- Tìm kiếm thành viên và bài viết; mở hồ sơ công khai trực tiếp từ kết quả tìm kiếm.
- Tìm kiếm, lọc, xem chi tiết, đăng và quản lý tin sản phẩm đã qua sử dụng.
- Khám phá tin từ trang chủ theo danh mục; tin mới/cập nhật bắt buộc thuộc một danh mục hợp lệ.
- Hạn mức một tin miễn phí mỗi ngày; gói lượt đăng trả phí và gói đẩy tin do Admin cấu hình, Manager/Admin đối soát thanh toán thủ công.
- Chỉ đánh dấu tin đã bán sau khi người mua và người bán cùng xác nhận trong hội thoại; người mua có giao dịch hoàn tất được đánh giá sản phẩm một lần.
- Nhắn tin theo sản phẩm hoặc trực tiếp; lưu lịch sử, cập nhật realtime và trạng thái đã đọc.
- Khám phá nhóm theo danh mục hàng hóa; tạo, sửa, xóa nhóm; xem riêng nhóm đã sở hữu và nhóm đã tham gia; tham gia nhóm công khai hoặc gửi yêu cầu vào nhóm riêng tư.
- Đăng bài trong nhóm, đính kèm ảnh; quản trị viên nhóm có thể bật/tắt duyệt bài, duyệt/từ chối bài viết và yêu cầu tham gia.
- Dashboard vận hành cho Manager/Admin: tìm kiếm người dùng, kiểm duyệt sản phẩm/bài viết/nhóm cộng đồng và xử lý báo cáo.
- Admin chuyển User/Manager lên Admin; Admin có tài khoản được tạo sớm hơn có thể hạ quyền Admin tạo sau. Admin có thể tự hạ quyền nếu không phải Admin hoạt động cuối cùng.
- Giao diện responsive, hỗ trợ chế độ sáng/tối và cài đặt PWA.

Các luồng marketplace, hạn mức đăng tin, đẩy tin, xác nhận giao dịch và đánh giá sau giao dịch được triển khai qua API thật. Thanh toán hiện là chuyển khoản QR và đối soát thủ công; hệ thống không kết nối cổng thanh toán, không giữ tiền và không xử lý vận chuyển. Admin phải cấu hình QR cùng ít nhất một gói dịch vụ trước khi người dùng có thể mua. Manager/Admin chỉ duyệt sau khi kiểm tra giao dịch thực nhận, số tiền, mã chuyển khoản và bằng chứng. Bot tự động chống spam chưa được triển khai. Nhóm được lưu trong bảng `groups` và dùng API `/api/groups`. Thông báo cho người dùng thông thường chưa được kết nối đầy đủ; một số khu vực giao diện cũ còn là nội dung giữ chỗ.

## Cấu trúc dự án

```text
backend/otech/   Spring Boot API, Maven Wrapper và kiểm thử Java
frontend/        React/Vite, npm lockfile và cấu hình PWA
```

Backend tổ chức theo tính năng (`auth`, `post`, `profile`); entity, bảo mật, cấu hình và gửi email nằm trong package `com.vn.otech`.

## Kiến trúc triển khai

Sơ đồ dưới đây mô tả cách các thành phần kết nối khi phát triển local và khi triển khai theo mô hình dự kiến. Repository chưa có cấu hình hạ tầng production.

```mermaid
flowchart LR
   Browser[Trình duyệt người dùng]
   Frontend[React/Vite<br/>Local: localhost:5173<br/>Triển khai: static host HTTPS, thư mục dist]
   Backend[Spring Boot REST API<br/>Local: localhost:8080<br/>Production: chưa cấu hình]
   Database[(PostgreSQL<br/>Local: localhost:5432<br/>Production: dịch vụ quản lý, dự kiến)]
   Redis[(Redis<br/>Local: localhost:6379)]
   Mail[SMTP]
   Images[Cloudinary<br/>tùy chọn, dùng cho ảnh đại diện]

   Browser -->|Tải giao diện| Frontend
   Browser -->|REST /api, bearer JWT| Backend
   Frontend -. cấu hình VITE_API_URL .-> Backend
   Backend -->|JDBC| Database
   Backend -->|Bộ đếm rate limit đăng nhập| Redis
   Backend -->|Mã xác minh và khôi phục| Mail
   Backend -. tải ảnh .-> Images
```

Frontend và backend là hai tiến trình riêng. Khi triển khai, cần cấu hình URL API ở thời điểm build frontend, CORS ở backend và secret ở môi trường chạy backend. SMTP và Cloudinary là dịch vụ ngoài; chỉ cần bật khi sử dụng các luồng tương ứng.

## Công nghệ

- Java 21 và Maven Wrapper
- Node.js và npm
- PostgreSQL
- Redis để lưu bộ đếm đăng nhập sai và trạng thái khóa dùng chung giữa các instance API
- SMTP để gửi mã xác minh và khôi phục mật khẩu
- Cloudinary để bật tải ảnh đại diện

Hibernate không tự tạo schema vì `spring.jpa.hibernate.ddl-auto=none`. Toàn bộ schema và migration database, gồm danh mục, billing, credit đăng tin, giao dịch xác nhận và đánh giá, nằm trong một file `script.sql` ở thư mục workspace. Chạy duy nhất file này bằng pgAdmin hoặc psql để thiết lập database mới hoặc nâng cấp database hiện có. Script dùng `CREATE ... IF NOT EXISTS`, `ALTER ... ADD COLUMN IF NOT EXISTS`, seed có điều kiện và các thao tác đổi tên Page sang Group theo kiểu giữ nguyên dữ liệu; không drop/truncate bảng hay xóa các bản ghi hiện có. File `migrate_monetization.sql` và `migrate_pages_to_groups.sql` chỉ còn là migration độc lập nếu cần chạy riêng, không bắt buộc khi chạy `script.sql`.

## Cấu hình

Backend đọc các biến môi trường sau.

| Biến | Mục đích | Mặc định / ghi chú |
| --- | --- | --- |
| `DB_URL` | JDBC URL của PostgreSQL | `jdbc:postgresql://localhost:5432/Otech` |
| `DB_USERNAME`, `DB_PASSWORD` | Tài khoản cơ sở dữ liệu | Local mặc định dùng `postgres`; luôn đặt mật khẩu riêng qua môi trường |
| `REDIS_HOST`, `REDIS_PORT`, `REDIS_PASSWORD` | Kết nối Redis cho rate limit đăng nhập | `localhost`, `6379`, không mật khẩu |
| `JWT_SECRET` | Khóa ký JWT | Không có giá trị mặc định; bắt buộc khi chạy backend, dùng khóa ngẫu nhiên riêng tối thiểu 32 byte |
| `JWT_EXPIRATION_MS` | Thời hạn JWT, mili giây | `86400000` |
| `SERVER_PORT` | Cổng API | `8080` |
| `CORS_ALLOWED_ORIGINS` | Danh sách origin frontend, phân tách bằng dấu phẩy | `http://localhost:5173` |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD` | Kết nối SMTP | Host mặc định `smtp.gmail.com`, cổng `587`; credential tùy chọn và chỉ cấu hình qua môi trường |
| `MAIL_FROM` | Địa chỉ gửi email | Mặc định lấy từ `MAIL_USERNAME` |
| `MAIL_SMTP_AUTH`, `MAIL_SMTP_STARTTLS` | Xác thực SMTP và TLS | Xác thực mặc định tắt; STARTTLS mặc định bật |
| `CLOUDINARY_CLOUD_NAME`, `CLOUDINARY_API_KEY`, `CLOUDINARY_API_SECRET` | Lưu ảnh đại diện, ảnh bài viết và tin sản phẩm | Mặc định trống; upload chỉ bật khi cấu hình đủ ba giá trị từ cùng một tài khoản Cloudinary |
| `APP_MONETIZATION_FREE_LISTINGS_PER_DAY` | Số tin miễn phí mỗi ngày | `1`; thay đổi khi có chính sách được duyệt |
| `APP_MONETIZATION_TIME_ZONE` | Múi giờ tính hạn mức và thời hạn gói | `Asia/Ho_Chi_Minh` |
| `RESET_TOKEN_EXPIRATION_MINUTES` | Thời hạn mã khôi phục mật khẩu | `30` |
| `SIGNUP_OTP_EXPIRATION_MINUTES` | Thời hạn mã xác minh đăng ký | `10` |
| `LOGIN_MAX_FAILURES`, `LOGIN_LOCKOUT_MINUTES` | Số lần đăng nhập sai tối đa và thời hạn rate limit | `5` lần trong `15` phút |

Các credential chỉ được cấp qua biến môi trường, file `.env` local hoặc secret manager; `application.properties` không chứa secret mặc định. Backend tự nạp `.env` ở thư mục làm việc hiện tại hoặc `backend/otech/.env` khi chạy từ workspace root. API key phải đi cùng API secret thuộc cùng một Cloudinary account. Nếu Cloudinary trả lỗi `Invalid Signature`, kiểm tra lại Cloud name, API Key và API Secret trong Cloudinary Dashboard, sau đó khởi động lại backend. Không dùng `.env` của frontend để cấu hình backend. Nếu credential từng được lưu trong source hoặc lịch sử Git còn hiệu lực, hãy thu hồi và thay mới.

Để cấu hình backend local, sao chép `backend/otech/.env.example` thành `backend/otech/.env`, điền thông tin database và tạo `JWT_SECRET` ngẫu nhiên tối thiểu 32 byte. Điền Cloud name, API key và API secret từ cùng một Cloudinary account nếu cần upload; thông tin SMTP chỉ cần khi bật gửi email. `.env` đã được Git bỏ qua. Có thể thay bằng biến môi trường tương ứng; backend phải được khởi động lại sau khi cập nhật cấu hình.

Frontend đọc tùy chọn `VITE_API_URL`, mặc định là `/api`. Vite chuyển tiếp `/api` và `/ws` đến backend local; Nginx trong image Docker chuyển tiếp các đường dẫn này đến backend container. File mẫu nằm tại `frontend/.env.example`; có thể tạo `frontend/.env.local` để ghi URL API đầy đủ nếu cần gọi API ở host khác.

Các kiểm thử khởi động backend dùng profile `test` với H2 trong bộ nhớ và khóa ký dành riêng cho kiểm thử; chúng không cần credential của môi trường chạy ứng dụng.

## Bắt đầu

1. Cài Java 21, Node.js/npm, PostgreSQL và Redis; tạo cơ sở dữ liệu, khởi động Redis tại `localhost:6379` (hoặc cấu hình `REDIS_HOST`, `REDIS_PORT`, `REDIS_PASSWORD`), sau đó áp dụng `script.sql` được cung cấp cùng workspace:

   ```powershell
   Set-Location Otech
   psql -h localhost -U postgres -d Otech -f ..\script.sql
   ```

   Nếu database đã có dữ liệu, sao lưu trước rồi chạy lại **duy nhất** `script.sql` trên đúng database. Các bảng, kiểu enum, cột bổ sung và index dùng điều kiện tồn tại; seed mẫu không nhân bản dữ liệu. Migration Page sang Group chỉ đổi tên bảng/cột/enum tại chỗ để ứng dụng mới tiếp tục dùng dữ liệu cũ; không xóa bảng hoặc bản ghi. Không cần chạy thêm migration SQL nào khác. Đảm bảo URL và tài khoản cơ sở dữ liệu khớp với backend.
2. Sao chép `backend/otech/.env.example` thành `backend/otech/.env` rồi đặt thông tin database và `JWT_SECRET` ngẫu nhiên riêng cho môi trường (tối thiểu 32 byte). Cấu hình `MAIL_USERNAME`/`MAIL_PASSWORD` để gửi mã xác minh/khôi phục; cấu hình đủ ba biến Cloudinary để tải ảnh. Không commit file `.env`.
3. Khởi động backend:

   ```powershell
   Set-Location backend/otech
   .\mvnw.cmd spring-boot:run
   ```

   API mặc định chạy tại `http://localhost:8080`; health check nội bộ có tại `/actuator/health/readiness`.

4. Mở terminal khác, cài dependency và chạy frontend:

   ```powershell
   Set-Location frontend
   npm ci
   npm run dev
   ```

   Mở URL Vite in ra, thường là `http://localhost:5173`. Vite proxy API và WebSocket qua backend local; nếu cần gọi API ở host khác, đặt `VITE_API_URL` trong `frontend/.env.local` thành URL gốc `/api`. Origin frontend phải có trong `CORS_ALLOWED_ORIGINS` của backend.

## API hiện có

Các endpoint dùng tiền tố `/api`.

| Phương thức | Endpoint | Quyền truy cập | Chức năng |
| --- | --- | --- | --- |
| `POST` | `/auth/signup` | Công khai | Đăng ký và gửi mã xác minh |
| `POST` | `/auth/verify-signup` | Công khai | Xác minh đăng ký và cấp JWT |
| `POST` | `/auth/resend-signup-otp` | Công khai | Gửi lại mã xác minh |
| `POST` | `/auth/login` hoặc `/auth/signin` | Công khai | Đăng nhập và cấp JWT |
| `POST` | `/auth/logout` | Công khai; nhận bearer token nếu có | Thu hồi token hiện tại khi token được gửi |
| `POST` | `/auth/forgot-password` | Công khai | Yêu cầu mã khôi phục mật khẩu |
| `POST` | `/auth/reset-password` | Công khai | Đặt lại mật khẩu bằng mã |
| `GET` | `/posts` | Công khai | Lấy feed; gồm số like/bình luận/chia sẻ và trạng thái like của người xem đã đăng nhập |
| `POST` | `/posts` | Đã xác thực | Tạo bài viết văn bản, kèm tối đa một ảnh HTTPS tùy chọn |
| `PUT`, `DELETE` | `/posts/{postId}` | Chủ bài viết | Sửa bài viết hoặc ẩn bài viết của mình |
| `PUT`, `DELETE` | `/posts/{postId}/likes` | Đã xác thực | Like/unlike idempotent |
| `GET`, `POST` | `/posts/{postId}/comments` | Đọc công khai; tạo yêu cầu đăng nhập | Bình luận hoặc trả lời bình luận bằng `parentCommentId` |
| `PUT` | `/posts/{postId}/shares` | Đã xác thực | Chia sẻ bài viết; mỗi người dùng được tính tối đa một lượt cho mỗi bài |
| `GET` | `/profiles/{userId}` | Công khai | Hồ sơ thành viên, bài đăng và số liệu follow |
| `POST`, `DELETE` | `/profiles/{userId}/follow` | Đã xác thực | Theo dõi hoặc bỏ theo dõi thành viên |
| `GET` | `/search?q=` | Công khai | Tìm tối đa 20 thành viên đang hoạt động và 20 bài viết công khai theo từ khóa |
| `PATCH` | `/user/profile` | Đã xác thực | Cập nhật hồ sơ, có thể đổi mật khẩu |
| `POST` | `/user/profile/avatar` | Đã xác thực | Tải ảnh lên bằng multipart field `file` |
| `GET` | `/categories` | Công khai | Danh mục sản phẩm |
| `GET` | `/products` | Công khai | Tìm kiếm, lọc, sắp xếp và phân trang tin |
| `GET` | `/products/{productId}` | Công khai | Chi tiết tin đang bán hoặc đã bán |
| `GET` | `/user/products` | Đã xác thực | Danh sách tin của người dùng hiện tại |
| `POST` | `/products` | Đã xác thực | Đăng tin sản phẩm |
| `PUT` | `/products/{productId}` | Chủ tin hoặc Manager/Admin | Cập nhật nội dung và ảnh; thay thế toàn bộ request |
| `GET` | `/products/featured?categoryId=` | Công khai | Tin đang được đẩy trong danh mục (hoặc toàn marketplace) |
| `GET` | `/products/{productId}/reviews` | Công khai | Tổng hợp điểm và đánh giá từ giao dịch hoàn tất |
| `PATCH` | `/products/{productId}/status` | Chủ tin hoặc Manager/Admin | Chuyển sang `SELLING` hoặc `HIDDEN`; `SOLD` chỉ được đặt qua xác nhận giao dịch hai phía |
| `DELETE` | `/products/{productId}` | Chủ tin hoặc Manager/Admin | Lưu trữ tin bằng trạng thái `HIDDEN`, giữ lịch sử chat |
| `POST` | `/products/images` | Đã xác thực | Tải JPEG/PNG/WebP tối đa 8 MB cho tin sản phẩm hoặc bài viết; cần cấu hình Cloudinary |
| `GET` | `/conversations` | Đã xác thực | Liệt kê hội thoại; chỉ hiển thị một luồng cho mỗi người trò chuyện |
| `POST` | `/conversations` | Đã xác thực | Tạo/lấy hội thoại theo cặp người dùng; nhắn từ Marketplace dùng lại hội thoại trực tiếp hiện có |
| `GET` | `/conversations/{id}/messages` | Thành viên hội thoại | Lịch sử tin nhắn, phân trang cursor và tự đánh dấu đã đọc |
| `POST` | `/conversations/{id}/messages` | Thành viên hội thoại | Gửi tin dự phòng qua HTTP; gửi lại cùng `clientMessageId` không tạo bản sao |
| `POST` | `/conversations/{id}/read` | Thành viên hội thoại | Đánh dấu tin đến là đã đọc |
| `GET` | `/conversations/{id}/transaction` | Thành viên hội thoại sản phẩm | Xem trạng thái xác nhận của hai bên |
| `POST` | `/conversations/{id}/transaction/confirm` | Người mua hoặc người bán | Xác nhận giao dịch; chỉ hoàn tất sau khi cả hai bên xác nhận |
| `POST` | `/conversations/{id}/product-review` | Người mua trong giao dịch hoàn tất | Đánh giá sản phẩm một lần cho giao dịch |
| `GET` | `/billing/catalog`, `/billing/payment-requests` | Đã xác thực | Hạn mức đăng, gói đang bán, QR và lịch sử yêu cầu thanh toán |
| `POST` | `/billing/payment-requests` | Đã xác thực | Tạo yêu cầu chuyển khoản cho gói lượt đăng hoặc đẩy tin |
| `PATCH` | `/billing/payment-requests/{id}/proof` | Chủ yêu cầu | Gửi mã giao dịch ngân hàng hoặc ảnh biên lai |
| `GET` | `/manager/billing/payment-requests?status=PENDING` | Manager/Admin | Liệt kê yêu cầu theo trạng thái |
| `PATCH` | `/manager/billing/payment-requests/{id}` | Manager/Admin | Duyệt/từ chối sau đối soát thủ công |
| `GET`, `POST`, `PUT` | `/admin/billing/packages` | Admin | Tạo, xem và cập nhật gói; không đổi điều khoản khi còn yêu cầu chờ xử lý |
| `GET`, `PUT` | `/admin/billing/qr` | Admin | Xem/cấu hình QR thanh toán |
| `GET` | `/manager/dashboard` | Manager/Admin | Thống kê User, sản phẩm, bài viết, Page, báo cáo và Manager |
| `GET` | `/manager/users`, `/manager/products`, `/manager/posts`, `/manager/groups`, `/manager/reports` | Manager/Admin | Danh sách quản trị có tìm kiếm/lọc; phân trang bằng `page`/`size` (tối đa 100) |
| `PATCH` | `/manager/users/{id}/status` | Manager/Admin | Khóa/mở khóa tài khoản USER; không sửa tài khoản Manager/Admin |
| `PATCH` | `/manager/products/{id}/visibility`, `/manager/posts/{id}/visibility`, `/manager/groups/{id}/visibility` | Manager/Admin | Ẩn/hiện nội dung; sản phẩm đã bán không thể khôi phục thành đang bán |
| `PATCH` | `/manager/reports/{id}` | Manager/Admin | Chấp nhận báo cáo để ẩn/khóa đối tượng hoặc từ chối; chỉ xử lý báo cáo đang chờ |
| `POST` | `/admin/managers` | Admin | Tạo tài khoản Manager đã xác minh email |
| `PATCH`, `DELETE` | `/admin/managers/{id}` và `/admin/managers/{id}/status` | Admin | Đổi trạng thái Manager hoặc vô hiệu hóa tài khoản (xóa mềm) |
| `GET` | `/admin/users?search=&status=&page=&size=` | Admin | Liệt kê tài khoản Admin |
| `PATCH` | `/admin/users/{id}/role` | Admin | Chuyển USER/MANAGER/ADMIN; chỉ admin có `users.created_at` sớm hơn mới được hạ quyền admin khác; admin có thể tự hạ quyền nếu không phải admin hoạt động cuối |
| `GET` | `/groups?search=&categoryId=&page=&size=` | Công khai | Khám phá nhóm theo tên và danh mục hàng hóa |
| `GET` | `/groups/mine`, `/groups/joined` | Đã xác thực | Danh sách nhóm do người dùng sở hữu hoặc đã tham gia |
| `GET` | `/groups/{id}` | Công khai/nhóm riêng tư | Thông tin chi tiết nhóm |
| `POST`, `PUT`, `DELETE` | `/groups`, `/groups/{id}` | Đã xác thực; sửa/xóa chỉ dành cho chủ nhóm (Admin có thể xóa) | Tạo/sửa/xóa nhóm; mỗi nhóm gắn với danh mục hàng hóa |
| `POST`, `DELETE` | `/groups/{id}/membership` | Đã xác thực | Tham gia/rời nhóm công khai hoặc gửi/hủy yêu cầu vào nhóm riêng tư |
| `GET`, `PUT` | `/groups/{id}/join-requests` và `/groups/{id}/join-requests/{requestId}` | Chủ nhóm/Moderator | Liệt kê, chấp nhận hoặc từ chối yêu cầu tham gia |
| `GET`, `POST` | `/groups/{id}/posts` | Đọc nhóm công khai; đăng bài cần là thành viên | Xem/đăng bài viết văn bản và ảnh; bài thành viên chờ duyệt theo cấu hình nhóm |
| `GET`, `PUT` | `/groups/{id}/posts/pending`, `/groups/{id}/posts/{postId}/moderation?status=APPROVED\|REJECTED` | Chủ nhóm/Moderator | Duyệt hoặc từ chối bài đang chờ |
| `PUT`, `DELETE` | `/groups/{id}/posts/{postId}` | Tác giả; Moderator có thể quản lý bài | Sửa hoặc xóa bài viết nhóm |

Dashboard dùng chung tại `/manager` cho Manager và `/admin` cho Admin. Manager chỉ vận hành User/nội dung/báo cáo; Admin có thêm tab quản lý Manager, Admin và thay đổi vai trò. Thứ bậc Admin được xác định theo `users.created_at`; các admin có cùng thời điểm tạo tài khoản không thể hạ quyền lẫn nhau. Các thao tác quản trị được kiểm tra tại backend; khóa tài khoản cũng vô hiệu hóa JWT đang còn hạn.

`GET /products` nhận `search`, `categoryId`, `minPrice`, `maxPrice`, `condition`, `location`, `status`, `sort`, `cursor` và `limit` (tối đa 48). `sort` cho phép `newest`, `oldest`, `price-asc`, `price-desc`; mặc định chỉ trả `SELLING`, còn tin `HIDDEN` không xuất hiện công khai. Kết quả có dạng `{ "items": [...], "hasMore": true, "nextCursor": "..." }`; dùng cursor trả về cho trang tiếp theo.

## Chat WebSocket

Backend mở STOMP endpoint tại `/ws` (WebSocket thuần, không dùng token trong URL). Gửi JWT ở STOMP `CONNECT` native header `Authorization: Bearer <JWT>`, sau đó:

- Subscribe `/user/queue/messages`, `/user/queue/message-status` và `/user/queue/errors`.
- Gửi tin đến `/app/conversations/{conversationId}/messages` với `{ "clientMessageId": "<UUID>", "content": "..." }`.
- Đánh dấu đã đọc bằng `/app/conversations/{conversationId}/read`.

Mọi thao tác đều xác minh thành viên hội thoại ở backend; chỉ origin trong `CORS_ALLOWED_ORIGINS` được bắt tay WebSocket. Lỗi API dùng envelope `{ "error": { "code", "message", "details" } }`. Simple broker phù hợp cho local/một backend instance; nếu chạy nhiều instance cần thay bằng broker relay dùng chung.

Request cần xác thực gửi header `Authorization: Bearer <token>`. Frontend lưu token trong `localStorage` và gửi qua API helper dùng chung.

## Kiểm thử

Chạy frontend trong thư mục `frontend/`:

```powershell
npm run lint
npm run build
```

Chạy backend trong thư mục `backend/otech/`:

```powershell
.\mvnw.cmd test
```

Backend có unit test cho auth, email, post, profile, JWT, marketplace, chat và kiểm thử khởi động ứng dụng. Frontend có Playwright E2E cho marketplace, notification và một số trường hợp lỗi. CI chạy ESLint, SpotBugs, SonarQube (khi được cấu hình), backend test và Playwright E2E.

## Triển khai

GitHub Actions tại `.github/workflows/ci-cd.yml` chạy tuần tự bảy chặng: build → ESLint → SpotBugs/SonarQube → backend và Playwright tests → Trivy (dependency, secret, cấu hình) → build/push Docker → deploy SSH và đợi health check. Pull request và các branch khác chạy kiểm tra, gồm build Docker, nhưng không push image. Push lên default branch hoặc tag phát hành `v*` sẽ publish image lên GHCR; deploy tự động sau đó.

### Cấu hình lần đầu

1. Chuẩn bị máy Linux có Docker Compose v2, PostgreSQL và Redis (dịch vụ ngoài), DNS/HTTPS reverse proxy nếu public Internet. Cấp schema database tương thích trước khi deploy; schema SQL hiện không nằm trong repository Otech.
2. Tạo GitHub Actions secrets: `DEPLOY_HOST`, `DEPLOY_USER`, `DEPLOY_PATH` (đường dẫn tuyệt đối, chỉ gồm chữ/số/`._-/`), `DEPLOY_SSH_KEY`, `DEPLOY_KNOWN_HOSTS`, `GHCR_USERNAME` và `GHCR_READ_TOKEN` (chỉ cần quyền đọc package). `DEPLOY_KNOWN_HOSTS` phải chứa host key đã xác minh với nhà cung cấp máy chủ; workflow không tự tin cậy kết quả `ssh-keyscan`.
3. Trước lần deploy đầu tiên, tạo `DEPLOY_PATH` trên máy chủ, chép `deploy/.env.example` từ workspace đến đó, sao chép thành `.env`, đặt quyền `600` và điền database, Redis, JWT, CORS, SMTP/Cloudinary nếu dùng. Giữ file `.env` chỉ trên máy chủ; đặt `IMAGE_NAMESPACE` đúng theo owner/repository GHCR. Cổng public mặc định là `80`; TLS nên được kết thúc tại reverse proxy/load balancer. Mỗi lần deploy, workflow cập nhật `compose.prod.yaml` và `.env.example` nhưng không ghi đè `.env`.
4. Cấu hình tùy chọn Sonar bằng GitHub secret `SONAR_TOKEN` và variable `SONAR_PROJECT_KEY`; đặt `SONAR_HOST_URL` nếu dùng SonarQube tự quản lý. Sonar chỉ chạy trên default branch/tag phát hành (không đưa token vào job pull request); nếu thiếu token/project key thì SpotBugs vẫn chạy, còn bước Sonar bị bỏ qua.
5. Đẩy commit lên default branch để tự deploy image theo tag `sha-<7 ký tự>`. Tạo tag SemVer và push để phát hành có phiên bản:

   ```sh
   git tag -a v1.2.3 -m "Release v1.2.3"
   git push origin v1.2.3
   ```

   Hai image `backend` và `frontend` được gắn tag `v1.2.3` cùng SHA commit và deploy tự động sau khi toàn bộ chặng trước thành công. Tag theo nhánh default là `sha-<7 ký tự>`; tag đầy đủ `sha-<commit>` cũng được giữ.
6. Rollback: đặt `IMAGE_TAG` trong lệnh Compose về tag `vX.Y.Z` hoặc `sha-...` đã deploy trước đó, pull image rồi chạy Compose:

   ```sh
   IMAGE_TAG=sha-xxxxxxx docker compose -f compose.prod.yaml pull
   IMAGE_TAG=sha-xxxxxxx docker compose -f compose.prod.yaml up -d --wait
   ```

   Kiểm tra trạng thái bằng `docker compose ps` và log bằng `docker compose logs`.

Compose chỉ publish frontend; API/WebSocket đi qua reverse proxy Nginx và backend có readiness health check. Workflow triển khai yêu cầu secrets ở trên và môi trường production phải có `.env` hợp lệ trên host. GitHub Environment `production` có thể bật approval trước deploy trong repository settings.

## Nợ kỹ thuật và kế hoạch xử lý

Danh sách dưới đây sắp xếp các việc cần xử lý theo mức độ ưu tiên. P0 cần hoàn thành trước khi triển khai dùng thật; P1 trước khi mở staging; P2 nhằm cải thiện khả năng bảo trì và vận hành.

| Ưu tiên | Nợ kỹ thuật | Kế hoạch xử lý | Điều kiện hoàn tất |
| --- | --- | --- | --- |
| P0 | **Credential từng được commit:** cấu hình hiện không còn giá trị bí mật mặc định, nhưng credential từng xuất hiện trong lịch sử Git có thể vẫn còn hiệu lực. | Thu hồi/đổi các credential SMTP/Cloudinary và khóa JWT từng commit; giữ secret ngoài Git và cấp qua biến môi trường/secret manager riêng cho từng môi trường. | Credential cũ đã được thu hồi; source và cấu hình triển khai không chứa secret; mỗi môi trường dùng khóa riêng. |
| P0 | **Schema không nằm trong repository:** `script.sql` ở ngoài repo; Hibernate không tự tạo schema. | Đưa schema vào repository hoặc bổ sung công cụ migration có version; thêm hướng dẫn tạo database sạch. | Một contributor clone mới có thể tạo schema và chạy test/integration setup mà không cần file ngoài workspace. |
| P1 | **Thiếu coverage/API test:** backend unit test và một số luồng E2E đã chạy trong CI nhưng chưa có coverage report hoặc API test độc lập. | Bổ sung kiểm thử API cho auth/profile/posts và cấu hình báo cáo coverage/ngưỡng theo mục tiêu rubric. | Các luồng chính được kiểm tra tự động; pipeline tạo báo cáo coverage và đạt ngưỡng do nhóm thống nhất. |
| P1 | **Các miền ngoài marketplace/chat chưa hoàn chỉnh:** tương tác bài đăng, Page, thông báo, báo cáo và quản trị vẫn thiếu API/UI đầy đủ; có khu vực cũ chỉ đổi state cục bộ hoặc giữ chỗ. | Với từng user story còn lại, bổ sung acceptance criteria, API/UI, kiểm thử và cập nhật tài liệu; ẩn hoặc vô hiệu hóa phần chưa hỗ trợ. | 100% tính năng đã cam kết có acceptance criteria, luồng backend/frontend, kiểm thử và tài liệu tương ứng. |
| P1 | **Môi trường triển khai production chưa được cấu hình:** CI/CD, Docker, security scan, version image và health check đã có; máy chủ, secrets, TLS, monitoring/cảnh báo và lần deploy thực tế vẫn cần thiết lập. | Cấu hình GitHub secrets/environment, database/schema và host; chạy thử deploy/rollback; bổ sung giám sát/cảnh báo. | Pipeline deploy thành công trên môi trường thật; rollback đã thử và health/log/alert được theo dõi. |
| P1 | **Giới hạn mở rộng của rate limit đăng nhập:** bộ đếm thất bại trước đây nằm trong `ConcurrentHashMap` của `AuthService`, chỉ tồn tại trong một tiến trình và mất khi restart. | Dùng Redis làm bộ đếm dùng chung có thời hạn cho rate limit đăng nhập. | Ngưỡng rate limit được áp dụng nhất quán qua các instance và bộ đếm tự hết hạn. |
| P2 | **Thiếu tài liệu kiến trúc và dữ liệu:** chưa có đầy đủ sơ đồ nghiệp vụ, ngữ cảnh, thành phần, ERD và trình tự; chưa có từ điển dữ liệu, yêu cầu phi chức năng đo được và quyết định kiến trúc. | Bổ sung tài liệu cho các luồng và mô hình dữ liệu đang hoạt động; ghi lại lý do cho quyết định ảnh hưởng cấu trúc hệ thống. | Người tiếp nhận có thể lần theo luồng chính, hiểu schema và tra cứu lý do của quyết định kiến trúc. |

P0/P1/P2 là thứ tự ưu tiên đề xuất. Nhóm phát triển cần phân công người phụ trách và mốc thời gian cho từng hạng mục trong công cụ quản lý công việc.
