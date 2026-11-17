# ColoriSense

Ứng dụng Android hỗ trợ **phân tích màu từ ảnh và quản lý dữ liệu thí nghiệm** trong nghiên cứu khoa học. ColoriSense phục vụ khảo sát đáp ứng màu theo nồng độ, xây dựng đường chuẩn và kiểm tra mẫu trong phòng thí nghiệm.

## Chức năng

- Chụp hoặc chọn ảnh, đặt vùng đo elip và nhập nồng độ mẫu chuẩn.
- Trích xuất RGB, các tỷ số màu và thống kê từng vùng đo.
- Lập đường chuẩn tuyến tính OLS, chọn dải hồi quy và xem phần dư.
- Ghi nhận mẫu kiểm tra độc lập, đánh giá sai lệch/RSD theo tiêu chí của lab.
- Ước tính nồng độ mẫu khi đường chuẩn và dữ liệu kiểm tra đủ điều kiện.
- Lưu thí nghiệm cùng ảnh, vùng đo, số liệu, người đo và thông tin thí nghiệm.
- Xuất Excel, PDF, ZIP và hình đồ thị. Hỗ trợ nhập lại ZIP, xóa và khôi phục hồ sơ.

## Cài đặt và sử dụng

Tải APK tại [Releases](https://github.com/tapheret2/ColoriSense_Android/releases/latest). Yêu cầu **Android 8.0 trở lên**.

Mở **Bắt đầu phân tích**, chọn ảnh, xác định vùng đo và nồng độ, sau đó xem kết quả. Bổ sung thông tin người đo và chọn **Lưu thí nghiệm** để lưu hồ sơ.

## Phạm vi nghiên cứu

Cần kiểm soát ánh sáng, điều kiện chụp và quy trình chuẩn bị mẫu. R² cao không thay thế đánh giá độ đúng, độ chụm và thẩm định phương pháp. Đa thức bậc 2 chỉ dùng xem trước; lưu/xuất và tính nồng độ dùng OLS. Thời gian trên thẻ hồ sơ là thời điểm lưu.

## Build từ mã nguồn

Kotlin, Jetpack Compose, Android SDK 34, Gradle 8.9. Dùng JDK 17 trở lên và cấu hình Android SDK trên máy.

```powershell
./gradlew.bat :app:assembleDebug
```

APK nằm tại `app/build/outputs/apk/debug/app-debug.apk`. Bản APK hiện cung cấp là bản debug phục vụ thử nghiệm nghiên cứu.
