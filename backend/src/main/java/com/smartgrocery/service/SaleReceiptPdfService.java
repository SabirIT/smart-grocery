package com.smartgrocery.service;

import com.smartgrocery.dto.response.SaleResponse;

public interface SaleReceiptPdfService {

    byte[] generateInvoicePdf(SaleResponse sale);
}
