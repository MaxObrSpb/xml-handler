package ru.maksim;

import groovy.xml.XmlSlurper;
import groovy.xml.slurpersupport.GPathResult;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;

public class FileDownloader {

    public GPathResult downloadXml() {
        final String rawUrl = "https://expro.ru/bitrix/catalog_export/export_Sai.xml";
        GPathResult gPathResult = null;
        try {
            URL url = new URL(rawUrl);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();

            if (conn.getResponseCode() != 200) {
                throw new RuntimeException("HTTP ошибка: " + conn.getResponseCode());
            }
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                StringBuilder xmlBuilder = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) {
                    xmlBuilder.append(line).append("\n");
                }
                String cleanedXml = xmlBuilder.toString().replace("<?xml version=\"1.0\" encoding=\"utf-8\"?><!DOCTYPE yml_catalog SYSTEM \"shops.dtd\">", "");

                XmlSlurper slurper = new XmlSlurper();
                gPathResult = slurper.parseText(cleanedXml);

            }
        } catch (Exception e) {
            System.err.println("Ошибка: " + e.getMessage());
        }
        return gPathResult;
    }

}
