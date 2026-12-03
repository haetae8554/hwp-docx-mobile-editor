# 라이선스와 출처

## 앱과 배포물

앱 소스, UI 그래픽, 안내용 DOCX는 이 프로젝트에서 작성했습니다. MIT 라이선스는 고지를 유지하는 조건으로 상업적 이용, 수정, 배포, 판매를 허용합니다. 원문은 저장소의 LICENSE 및 APK의 assets/LICENSE.txt에 포함되어 있습니다. 앱에서 **앱 정보 → 라이선스**로 열 수 있습니다. [MIT 원문](LICENSE)

릴리스의 `releaseRuntimeClasspath`에는 외부 Maven 라이브러리가 없습니다. 앱은 단말에 설치된 Android의 Java, XML, 압축, UI 및 파일 선택기 API를 호출합니다. 한컴·Microsoft의 SDK, 상용 글꼴, 외부 아이콘, 광고 SDK는 APK에 포함되지 않습니다.

## 문서 형식

본 제품은 한컴의 HWP 문서 파일(.hwp) 공개 문서를 참고하여 개발하였습니다. 한컴은 공개 명세를 참고해 개발한 결과물의 저작권이 개발자에게 있다고 안내하고 제품 UI·매뉴얼·도움말·소스에 출처 문구를 요구합니다. 공개 명세 원본의 저작권과 재배포 조건은 한컴에 있습니다. 앱 이름에 등장하는 형식명은 지원 파일을 식별합니다. [한컴 문서 형식 이용 조건](https://www.hancom.com/support/downloadCenter/hwpOwpml)

DOCX 구현은 ECMA-376의 문서 표현을, HWP 컨테이너 처리는 Microsoft MS-CFB 구조를 참고했습니다. 이 저장소는 명세 원문을 배포하지 않습니다. [ECMA-376](https://ecma-international.org/publications-and-standards/standards/ecma-376/) · [MS-CFB](https://learn.microsoft.com/en-us/openspecs/windows_protocols/ms-cfb/)

## 개발 및 테스트 도구

| 구성 요소 | 버전 | 사용처와 고지 |
| --- | --- | --- |
| Gradle Wrapper | 8.13 | 빌드 실행 스크립트와 래퍼 JAR을 소스 저장소에 배포합니다. Gradle의 Apache-2.0 및 동봉 구성 요소 고지를 함께 제공합니다. |
| Android Gradle Plugin | 8.12.0 | 빌드 시 다운로드합니다. 공식 POM에 Apache-2.0으로 선언되어 있습니다. |
| JUnit | 4.13.2 | 단위 테스트, EPL-1.0 |
| Hamcrest Core | 1.3 | JUnit의 테스트 의존성, BSD 계열 New BSD License |
| GitHub Actions checkout 및 CodeQL Action | CI 설정에 커밋 고정 | 저장소를 내려받고 공개 소스에 보안 분석을 수행합니다. 액션 코드는 GitHub에서 실행합니다. |
| Android SDK, JDK | 로컬 설치 | 개발자가 별도로 설치한 도구를 호출합니다. SDK 배포와 사용에는 공급자의 약관이 적용됩니다. |

앱 빌드 플러그인의 클래스패스 및 릴리스 단위 테스트 클래스패스에서 확인한 Maven 구성 요소는 132개입니다. 각 버전과 본인 또는 부모 POM에 선언된 라이선스, 공식 출처를 기록했습니다. Gradle 배포판, JDK, SDK 자체의 구성은 각 배포판의 고지를 따릅니다. [개발 의존성 전체 목록](licenses/build-classpath.json) · [Gradle LICENSE](licenses/Gradle-LICENSE.txt) · [Gradle NOTICE](licenses/Gradle-NOTICE.txt) · [Android SDK 약관](https://developer.android.com/studio/terms)

호환성 검증에 사용한 외부 HWP·HWPX 샘플은 로컬에서만 사용했습니다. 별도 검증에 사용한 hwplib 1.1.11(Apache-2.0), python-docx(MIT), lxml(BSD 계열)도 앱이나 저장소에 배포하지 않습니다. 앱과 소스에는 이 프로젝트가 작성한 안내 문서와 테스트 데이터가 포함됩니다. [hwplib](https://github.com/neolord0/hwplib) · [python-docx](https://github.com/python-openxml/python-docx/blob/master/LICENSE) · [lxml](https://lxml.de/intro.html#license)
