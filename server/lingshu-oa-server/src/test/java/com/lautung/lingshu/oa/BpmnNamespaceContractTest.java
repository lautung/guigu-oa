package com.lautung.lingshu.oa;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ClassPathResource;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.InputStream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 随包发布的流程定义属于灵枢办公域名空间（#311）。BPMN 的 {@code targetNamespace}
 * 是部署身份的公开面，旧品牌域不能回流；这里直接读 classpath 里的三份演示/考勤流程。
 */
class BpmnNamespaceContractTest {

    private static final String PRODUCT_NAMESPACE = "https://lautung.dev/lingshu-oa/";

    @ParameterizedTest
    @ValueSource(strings = {
            "processes/demo-approval.bpmn20.xml",
            "processes/attendance-leave.bpmn20.xml",
            "processes/attendance-overtime.bpmn20.xml"})
    void targetNamespaceUsesTheProductDomain(String resource) throws Exception {
        try (InputStream input = new ClassPathResource(resource).getInputStream()) {
            String namespace = DocumentBuilderFactory.newInstance()
                    .newDocumentBuilder()
                    .parse(input)
                    .getDocumentElement()
                    .getAttribute("targetNamespace");

            assertTrue(namespace.startsWith(PRODUCT_NAMESPACE),
                    resource + " 的 targetNamespace 应以 " + PRODUCT_NAMESPACE + " 开头，实际为 " + namespace);
        }
    }
}
