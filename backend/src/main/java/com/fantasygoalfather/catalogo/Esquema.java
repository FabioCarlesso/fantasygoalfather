package com.fantasygoalfather.catalogo;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.LinkedHashMap;
import java.util.Map;

/** Esquema tático (ex.: 4-3-3) com o número de vagas por posição. Seed na migration V2. */
@Entity
@Table(name = "esquema")
public class Esquema {

    @Id
    private Integer id;

    @Column(nullable = false, unique = true, length = 10)
    private String codigo;

    @Column(nullable = false)
    private Integer gol;

    @Column(nullable = false)
    private Integer lat;

    @Column(nullable = false)
    private Integer zag;

    @Column(nullable = false)
    private Integer mei;

    @Column(nullable = false)
    private Integer ata;

    @Column(nullable = false)
    private Integer tec;

    protected Esquema() {
    }

    public Integer getId() {
        return id;
    }

    public String getCodigo() {
        return codigo;
    }

    /** Vagas por código de posição, na ordem GOL, LAT, ZAG, MEI, ATA, TEC. */
    public Map<String, Integer> vagas() {
        Map<String, Integer> vagas = new LinkedHashMap<>();
        vagas.put("GOL", gol);
        vagas.put("LAT", lat);
        vagas.put("ZAG", zag);
        vagas.put("MEI", mei);
        vagas.put("ATA", ata);
        vagas.put("TEC", tec);
        return vagas;
    }
}
