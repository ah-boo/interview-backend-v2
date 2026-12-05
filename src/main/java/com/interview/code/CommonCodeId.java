package com.interview.code;

import java.io.Serializable;

import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** {@link CommonCode} 의 기본 키: 그룹 코드 + 코드 값. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class CommonCodeId implements Serializable {

    private static final long serialVersionUID = 1L;

    private String groupCode;
    private String code;
}
