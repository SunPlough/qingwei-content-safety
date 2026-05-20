# Windows 启动说明

## 前提

- 已安装 **JDK 17 或更高**
- 项目根目录里已经自带 `mvnw` / `mvnw.cmd`

## 启动

```powershell
.\mvnw.cmd spring-boot:run
```

## 浏览器实时测试

服务启动后直接打开：

```text
http://localhost:8080/
```

这是项目自带的 UTF-8 测试页，适合直接输入中文文本并实时查看检测结果。

## PowerShell 测试

也可以执行：

```powershell
.\scripts\test-word.ps1
```
