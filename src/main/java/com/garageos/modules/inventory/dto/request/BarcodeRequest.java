package com.garageos.modules.inventory.dto.request;

import lombok.Data;

/** Optional body of POST /items/{id}/barcode. */
@Data
public class BarcodeRequest {

    /** true = replace an existing, enabled barcode with a new value (old labels stop resolving). */
    private Boolean reissue;
}
