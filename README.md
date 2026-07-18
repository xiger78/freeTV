# freeTV

한국어 Android TV·라디오 스트리밍 앱입니다. Kotlin과 Jetpack Compose로 작성되었습니다.

## 주요 기능

- 미국, 일본, 한국, 중국, 북한의 공개 TV 및 인터넷 라디오 채널
- Media3(ExoPlayer) 기반 HLS/오디오 재생
- 이전·현재·다음 채널 이동 및 실시간 주소 공유
- 나라 및 채널별 메뉴 표시 설정
- 매일 오전 6시 WorkManager 기반 플레이리스트 자동 갱신
- 사용자 지정 M3U 또는 iptv-org JSON 주소
- 한국 축구(K League)·야구(KBO) 최근/예정 경기 목록
- 방송 자체 자막 트랙 표시

## 데이터 출처

- TV: [iptv-org 공개 API](https://github.com/iptv-org/api)
- 라디오: [Radio Browser](https://www.radio-browser.info/)
- 경기 일정: ESPN 공개 scoreboard endpoint

채널 주소와 편성 정보는 외부 제공자가 관리하므로 가용성이 보장되지 않습니다. 저작권자가
공개한 스트림만 사용해야 하며, 유료 콘텐츠나 지역 제한을 우회하는 기능은 제공하지 않습니다.

## 알려진 제한

- 실시간 음성을 번역하는 자막은 별도의 음성 인식·번역 서비스와 API 키가 필요합니다. 현재
  버전은 스트림에 포함된 자막 트랙만 재생합니다.
- `저장`은 Android 공유 시트를 통해 채널 이름과 주소를 파일/메모 앱 등에 보관합니다.
  실시간 방송 녹화는 제공자 권리와 Android 포그라운드 서비스 정책 확인이 필요해 포함하지
  않았습니다.
- WorkManager 작업은 배터리 최적화 때문에 오전 6시 이후 지연 실행될 수 있습니다.
- 스포츠 일정 endpoint는 비공식 공개 endpoint이므로 공급자 변경 시 동작하지 않을 수 있습니다.

## 빌드

```bash
./gradlew assembleDebug
```

결과 APK: `app/build/outputs/apk/debug/app-debug.apk`
