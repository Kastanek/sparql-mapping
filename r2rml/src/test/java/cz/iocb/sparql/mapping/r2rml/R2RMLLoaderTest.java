package cz.iocb.sparql.mapping.r2rml;

import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.Test;



class R2RMLLoaderTest
{
    @Test
    void skeletonThrowsUntilImplemented()
    {
        R2RMLLoader loader = new R2RMLLoader();
        assertThrows(UnsupportedOperationException.class, () -> loader.load(null, null, null));
    }
}
