async function crmCsrfRequestInterceptor(request) {
    const target = new URL(request.url, window.location.href);
    const csrfUrl = new URL("../api/v1/auth/csrf", window.location.href);
    const apiPath = csrfUrl.pathname.slice(0, -"/v1/auth/csrf".length);
    const safeMethod = ["GET", "HEAD", "OPTIONS", "TRACE"].includes((request.method || "GET").toUpperCase());
    if (safeMethod || target.origin !== window.location.origin || !target.pathname.startsWith(apiPath + "/")
            || target.pathname === apiPath + "/v1/auth/register-host") return request;

    const response = await fetch(csrfUrl, {
        credentials: "same-origin",
        cache: "no-store",
        headers: { Accept: "application/json" }
    });
    if (!response.ok) throw new Error("Không thể lấy CSRF token. Vui lòng tải lại Swagger và thử lại.");
    const { data } = await response.json();
    if (data?.headerName !== "X-CSRF-TOKEN" || !data.token) throw new Error("Phản hồi CSRF không hợp lệ.");

    request.credentials = "same-origin";
    request.headers = request.headers || {};
    for (const name of Object.keys(request.headers)) {
        if (name.toLowerCase() === data.headerName.toLowerCase()) delete request.headers[name];
    }
    request.headers[data.headerName] = data.token;
    return request;
}
