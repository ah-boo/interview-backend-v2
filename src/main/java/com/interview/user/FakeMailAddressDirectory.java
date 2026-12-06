package com.interview.user;

import java.util.Locale;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** app.hr.mode=fake: 사번을 소문자로 한 지어낸 주소(예시용 도메인 example.com. 실제로 가지 않는다). 사번이 비었으면 주소가 없다. */
@Component
@ConditionalOnProperty(prefix = "app.hr", name = "mode", havingValue = "fake", matchIfMissing = true)
public class FakeMailAddressDirectory implements MailAddressDirectory {

    @Override
    public Optional<String> emailOf(String employeeNo) {
        if (employeeNo == null || employeeNo.trim().isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(employeeNo.trim().toLowerCase(Locale.ROOT) + "@example.com");
    }
}
