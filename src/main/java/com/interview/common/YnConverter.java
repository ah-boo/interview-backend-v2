package com.interview.common;

import javax.persistence.AttributeConverter;
import javax.persistence.Converter;

/**
 * 예 · 아니오 값을 새 DB 설계의 모양(`VARCHAR2(1 CHAR)` 의 `Y` · `N`)으로 저장한다.
 * 새 DB 설계로 옮긴 표에서 `@Convert(converter = YnConverter.class) @Column(length = 1)` 로 쓴다.
 * Hibernate 의 `yes_no` 형은 CHAR(1) 로 잡혀 설계(VARCHAR2)와 어긋나므로 쓰지 않는다.
 */
@Converter
public class YnConverter implements AttributeConverter<Boolean, String> {

    @Override
    public String convertToDatabaseColumn(Boolean value) {
        if (value == null) {
            return null;
        }
        return value ? "Y" : "N";
    }

    @Override
    public Boolean convertToEntityAttribute(String value) {
        if (value == null) {
            return null;
        }
        return "Y".equals(value);
    }
}
