/**
 * 서비스 워커 (NFR-UX-05). 하는 일은 하나: 연결이 끊긴 채 화면을 열면 오프라인 안내(offline.html)를 보여 준다.
 *
 * - 설치할 때 안내 페이지와 아이콘만 미리 저장한다
 * - 페이지 이동 요청이 네트워크 오류로 실패할 때만 안내 페이지로 대신한다 (서버가 준 오류 응답은 그대로 보여 준다)
 * - 페이지·API 응답은 저장하지 않는다: 궁합·북마크처럼 사람마다 다른 정보가 기기에 남거나 오래된 화면이 보이지 않게
 * - 내용을 바꾸면 VERSION을 올린다. 새 버전이 켜지면 예전 저장분을 지운다
 */
const VERSION = "v1";
const CACHE = `pickly-offline-${VERSION}`;
const OFFLINE_URL = "/offline.html";
const PRECACHE = [OFFLINE_URL, "/icons/icon-192.png"];

self.addEventListener("install", (event) => {
  event.waitUntil(
    caches
      .open(CACHE)
      .then((cache) => cache.addAll(PRECACHE.map((url) => new Request(url, { cache: "reload" }))))
      .then(() => self.skipWaiting()),
  );
});

self.addEventListener("activate", (event) => {
  event.waitUntil(
    caches
      .keys()
      .then((keys) =>
        Promise.all(keys.filter((key) => key.startsWith("pickly-") && key !== CACHE).map((key) => caches.delete(key))),
      )
      .then(() => self.clients.claim()),
  );
});

self.addEventListener("fetch", (event) => {
  const { request } = event;
  // 화면(문서) 이동만 다룬다. 이미지·스크립트·API는 브라우저가 평소대로 처리한다
  if (request.mode !== "navigate") {
    if (request.method === "GET" && PRECACHE.includes(new URL(request.url).pathname)) {
      event.respondWith(caches.match(request).then((hit) => hit || fetch(request)));
    }
    return;
  }
  event.respondWith(
    fetch(request).catch(async () => {
      const offline = await caches.match(OFFLINE_URL);
      return offline || Response.error();
    }),
  );
});
