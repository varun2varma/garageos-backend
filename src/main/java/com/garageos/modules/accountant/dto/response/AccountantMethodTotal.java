package com.garageos.modules.accountant.dto.response;

import lombok.Builder;
import lombok.Getter;

/** Money collected with one payment method (integer paise). */
@Getter
@Builder
public class AccountantMethodTotal {

    private String method;

    private long count;

    private long totalMinor;
}
