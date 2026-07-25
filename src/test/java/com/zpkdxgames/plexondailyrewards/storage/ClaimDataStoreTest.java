package com.zpkdxgames.plexondailyrewards.storage;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ClaimDataStoreTest {
    @Test
    void parsesQuotedCsvFieldsAndEscapedQuotes() {
        List<String> values = ClaimDataStore.parseCsv(
                "UPSERT,uuid,default,1,2,1,3,4,\"Player, \"\"One\"\"\",5"
        );
        assertEquals(10, values.size());
        assertEquals("Player, \"One\"", values.get(8));
    }

    @Test
    void parsesTheMonthlyStorageColumns() {
        List<String> values = ClaimDataStore.parseCsv(
                "UPSERT,uuid,default,1,2,1,3,4,Player,5,202607,6"
        );
        assertEquals(12, values.size());
        assertEquals("202607", values.get(10));
        assertEquals("6", values.get(11));
    }
}
