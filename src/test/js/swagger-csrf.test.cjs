const { test } = require("node:test");
const assert = require("node:assert/strict");
const { readFileSync } = require("node:fs");
const { resolve } = require("node:path");
const { runInNewContext } = require("node:vm");
const script = readFileSync(resolve(__dirname, "../../main/resources/swagger/csrf-interceptor.js"), "utf8");

function client(fetch, href = "http://localhost:8080/swagger-ui/index.html") {
    return runInNewContext(script + "\ncrmCsrfRequestInterceptor", { URL, fetch, window: { location: new URL(href) } });
}

test("fetches a fresh CSRF token with cookies for each unsafe request, replacing stale authorization", async () => {
    let calls = 0;
    const intercept = client(async (url, options) => {
        assert.equal(url.href, "http://localhost:8080/api/v1/auth/csrf");
        assert.equal(options.credentials, "same-origin");
        assert.equal(options.cache, "no-store");
        const token = `fresh-${++calls}`;
        return { ok: true, json: async () => ({ data: { token, headerName: "X-CSRF-TOKEN" } }) };
    });
    for (const path of ["login", "refresh", "logout", "login"]) {
        const request = await intercept({ url: `/api/v1/auth/${path}`, method: "POST", headers: { "x-csrf-token": "stale" } });
        assert.equal(request.headers["X-CSRF-TOKEN"], `fresh-${calls}`);
        assert.equal(request.headers["x-csrf-token"], undefined);
        assert.equal(request.credentials, "same-origin");
    }
    assert.equal(calls, 4);
});

test("does not fetch tokens for safe methods, UC01 registration, external origins or non-API paths", async () => {
    const intercept = client(() => { throw new Error("Unexpected CSRF fetch"); });
    for (const [method, url] of [["GET", "/api/v1/auth/me"], ["OPTIONS", "/api/v1/auth/login"],
            ["POST", "/api/v1/auth/register-host"], ["POST", "https://external.example/api/v1/auth/login"],
            ["POST", "/other"]]) {
        const request = { method, url };
        assert.equal(await intercept(request), request);
        assert.equal(request.headers, undefined);
    }
});

test("resolves the CSRF endpoint under the servlet context path", async () => {
    const intercept = client(async url => {
        assert.equal(url.href, "http://localhost:8080/crm/api/v1/auth/csrf");
        return { ok: true, json: async () => ({ data: { token: "fresh", headerName: "X-CSRF-TOKEN" } }) };
    }, "http://localhost:8080/crm/swagger-ui/index.html");
    const request = await intercept({ method: "PATCH", url: "/crm/api/v1/customers/1" });
    assert.equal(request.headers["X-CSRF-TOKEN"], "fresh");
});

test("stops the request when token bootstrap fails or returns an unexpected header", async () => {
    for (const response of [{ ok: false },
            { ok: true, json: async () => ({ data: { token: "value", headerName: "Authorization" } }) }]) {
        await assert.rejects(client(async () => response)({ method: "POST", url: "/api/v1/auth/login" }), /CSRF/);
    }
});
