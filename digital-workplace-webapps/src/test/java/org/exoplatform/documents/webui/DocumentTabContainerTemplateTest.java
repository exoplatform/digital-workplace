/*
 * Copyright (C) 2026 eXo Platform SAS.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program. If not, see <http://www.gnu.org/licenses/>.
 */
package org.exoplatform.documents.webui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.MockedStatic;

import org.exoplatform.groovyscript.GroovyTemplate;
import org.exoplatform.portal.application.PortalRequestContext;
import org.exoplatform.portal.webui.container.UIContainer;
import org.exoplatform.portal.webui.container.UITabContainer;
import org.exoplatform.portal.webui.util.Util;
import org.exoplatform.portal.webui.workspace.UIPortalApplication;
import org.exoplatform.web.application.JavascriptManager;
import org.exoplatform.web.application.RequireJS;
import org.exoplatform.webui.core.lifecycle.WebuiBindingContext;

/**
 * Renders the documents tab template, as shipped, with portal's template engine
 * and reads back with an HTML parser the titles and the documents address it
 * writes, and the element it writes a tab's content in.
 */
class DocumentTabContainerTemplateTest {

  private static final Path   TEMPLATE     =
                                       Path.of("src/main/webapp/groovy/documents/webui/UIDocumentTabContainer.gtmpl");

  private static final String CONTEXT_PATH = "/portal";

  private static final int    VIEW_MODE    = 0;

  private static final int    EDIT_MODE    = 1;

  @ParameterizedTest
  @MethodSource("titles")
  void theTitlesAreWrittenAsText(String title) throws Exception {
    Document page = render(title, "dw", VIEW_MODE);

    assertText(page, "div.header a", title);
    assertText(page, "a.tabsTitle", title);
  }

  @ParameterizedTest
  @MethodSource("titles")
  void theTabTitleIsWrittenAsTextInEditMode(String title) throws Exception {
    Document page = render(title, "dw", EDIT_MODE);

    assertText(page, "a[data-toggle=tab]", title);
  }

  @ParameterizedTest
  @MethodSource("siteNames")
  void theSiteNameIsWrittenInTheDocumentsAddress(String siteName) throws Exception {
    Document page = render("Documents", siteName, VIEW_MODE);

    Element link = page.selectFirst("div.header a");
    assertEquals(CONTEXT_PATH + "/" + siteName + "/drives", link.attr("href"), page.outerHtml());
    assertEquals(List.of("class", "href", "v-pre"), keys(link), page.outerHtml());
  }

  @Test
  void theContentOfATabIsNotCompiled() throws Exception {
    Document page = render("Documents", "dw", VIEW_MODE);

    assertEquals(1, page.select("v-tab-item > div[v-pre] > p.content").size(), page.outerHtml());
  }

  static String[] titles() {
    return new String[] { "Documents", "R&D", "R&amp;D", "it's", "a<b", "{{ name }}" };
  }

  static String[] siteNames() {
    return new String[] { "dw", "R&D", "R&amp;D", "it's", "50\" wide", "a<b" };
  }

  private void assertText(Document page, String selector, String text) {
    List<Element> elements = page.select(selector);

    assertEquals(1, elements.size(), page.outerHtml());
    assertEquals(text, elements.get(0).text(), page.outerHtml());
    assertTrue(elements.get(0).hasAttr("v-pre"), page.outerHtml());
  }

  private static List<String> keys(Element element) {
    return element.attributes().asList().stream().map(attribute -> attribute.getKey()).toList();
  }

  private Document render(String title, String siteName, int modeState) throws Exception {
    UIContainer child = mock(UIContainer.class);
    when(child.getId()).thenReturn("child");
    when(child.getTitle()).thenReturn(title);
    when(child.isRendered()).thenReturn(true);
    UITabContainer uiContainer = mock(UITabContainer.class);
    when(uiContainer.getId()).thenReturn("tabs");
    when(uiContainer.getTitle()).thenReturn(title);
    when(uiContainer.getChildren()).thenReturn(List.of(child));
    when(uiContainer.event(anyString())).thenReturn("#");
    when(uiContainer.event(anyString(), anyString())).thenReturn("#");
    when(uiContainer.getTabState(any(), any())).thenReturn("");

    RequireJS requireJS = mock(RequireJS.class, RETURNS_SELF);
    JavascriptManager javascriptManager = mock(JavascriptManager.class);
    when(javascriptManager.require(anyString())).thenReturn(requireJS);
    when(javascriptManager.require(anyString(), anyString())).thenReturn(requireJS);
    PortalRequestContext requestContext = mock(PortalRequestContext.class);
    when(requestContext.getJavascriptManager()).thenReturn(javascriptManager);
    when(requestContext.getPortalOwner()).thenReturn(siteName);
    when(requestContext.getRequestContextPath()).thenReturn(CONTEXT_PATH);
    WebuiBindingContext bindingContext = mock(WebuiBindingContext.class);
    when(bindingContext.getRequestContext()).thenReturn(requestContext);
    when(bindingContext.appRes(anyString())).thenAnswer(invocation -> invocation.getArgument(0));
    UIPortalApplication portalApplication = mock(UIPortalApplication.class);
    when(portalApplication.getModeState()).thenReturn(modeState);

    StringWriter writer = new StringWriter();
    doAnswer(invocation -> {
      writer.write("<p class=\"content\">content</p>");
      return null;
    }).when(uiContainer).renderUIComponent(child);

    try (MockedStatic<Util> util = mockStatic(Util.class)) {
      util.when(Util::getUIPortalApplication).thenReturn(portalApplication);

      GroovyTemplate groovyTemplate = new GroovyTemplate(Files.readString(TEMPLATE, StandardCharsets.UTF_8));
      Map<String, Object> binding = new HashMap<>();
      binding.put("_ctx", bindingContext);
      binding.put("uicomponent", uiContainer);
      groovyTemplate.render(writer, binding);
      return Jsoup.parseBodyFragment(writer.toString());
    }
  }

}
