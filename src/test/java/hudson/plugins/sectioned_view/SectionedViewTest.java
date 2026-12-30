package hudson.plugins.sectioned_view;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import hudson.markup.RawHtmlMarkupFormatter;
import hudson.model.Descriptor;
import hudson.model.FreeStyleProject;
import hudson.model.Item;
import hudson.model.ItemGroup;
import hudson.model.View;
import hudson.util.DescribableList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import jenkins.model.Jenkins;
import org.htmlunit.Page;
import org.htmlunit.html.DomElement;
import org.htmlunit.html.DomNode;
import org.htmlunit.html.HtmlButton;
import org.htmlunit.html.HtmlForm;
import org.htmlunit.html.HtmlInput;
import org.htmlunit.html.HtmlPage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.jvnet.hudson.test.Issue;
import org.jvnet.hudson.test.JenkinsRule;
import org.jvnet.hudson.test.MockAuthorizationStrategy;
import org.jvnet.hudson.test.junit.jupiter.WithJenkins;

@WithJenkins
class SectionedViewTest {

    private JenkinsRule j;

    @BeforeEach
    void beforeEach(JenkinsRule rule) {
        j = rule;
    }

    @Test
    @Issue("JENKINS-37174")
    void doNotEnumerateItemsRepeatedly() throws Exception {
        FreeStyleProject show = j.createFreeStyleProject();
        FreeStyleProject hide = j.createFreeStyleProject();

        SectionedView sw = new SectionedView("sw");
        j.jenkins.addView(sw);
        DescribableList<SectionedViewSection, Descriptor<SectionedViewSection>> sections = (DescribableList<SectionedViewSection, Descriptor<SectionedViewSection>>) sw.getSections();

        JobGraphsSection jgs = spy(new JobGraphsSection("jgs", SectionedViewSection.Width.THIRD, SectionedViewSection.Positioning.LEFT));
        ListViewSection lvs = spy(new ListViewSection("lvs", SectionedViewSection.Width.THIRD, SectionedViewSection.Positioning.CENTER));
        TestResultViewSection trvs = spy(new TestResultViewSection("trvs", SectionedViewSection.Width.THIRD, SectionedViewSection.Positioning.RIGHT));
        sections.add(jgs);
        sections.add(lvs);
        sections.add(trvs);
        for (SectionedViewSection section : sections) {
            section.setIncludeRegex(".*" + show.getName() + ".*");
        }

        JenkinsRule.WebClient wc = j.createWebClient();
        String content = wc.getPage(j.jenkins).getWebResponse().getContentAsString();
        assertThat(content, containsString(show.getName()));
        assertThat(content, containsString(hide.getName()));

        content = wc.getPage(sw).getWebResponse().getContentAsString();

        assertThat(content, containsString(show.getName()));
        assertThat(content, not(containsString(hide.getName())));
        assertThat(content, containsString("jgs"));
        assertThat(content, containsString("lvs"));
        assertThat(content, containsString("trvs"));

        verify(jgs, times(1)).getItems(any(ItemGroup.class));
        verify(lvs, times(1)).getItems(any(ItemGroup.class));
        verify(trvs, times(1)).getItems(any(ItemGroup.class));
    }

    @Test
    @Issue("JENKINS-44987")
    void htmlUI() throws Exception {
        String MARKUP = "<div><b><a href=\"adsf\" rel=\"nofollow noopener noreferrer\">LVS</a></b></div>";

        j.jenkins.setMarkupFormatter(new RawHtmlMarkupFormatter(false));

        SectionedView sw = new SectionedView("SW");
        j.jenkins.addView(sw);
        DescribableList<SectionedViewSection, Descriptor<SectionedViewSection>> sections = (DescribableList<SectionedViewSection, Descriptor<SectionedViewSection>>) sw.getSections();
        sections.add(new ListViewSection(MARKUP, SectionedViewSection.Width.THIRD, SectionedViewSection.Positioning.CENTER));

        JenkinsRule.WebClient wc = j.createWebClient();
        String content = wc.getPage(sw).getWebResponse().getContentAsString();
        assertThat(content, containsString(MARKUP));
    }

    @Test
    void textSectionNoneStyleDoesNotRenderAlert() throws Exception {
        SectionedView sw = new SectionedView("sw");
        j.jenkins.addView(sw);
        DescribableList<SectionedViewSection, Descriptor<SectionedViewSection>> sections =
            (DescribableList<SectionedViewSection, Descriptor<SectionedViewSection>>) sw.getSections();

        sections.add(new TextSection("none-section", SectionedViewSection.Width.FULL,
            SectionedViewSection.Positioning.CENTER, "plain text", TextSection.Style.NONE));
        sections.add(new TextSection("info-section", SectionedViewSection.Width.FULL,
            SectionedViewSection.Positioning.CENTER, "info text", TextSection.Style.INFO));

        JenkinsRule.WebClient wc = j.createWebClient();
        String content = wc.getPage(sw).getWebResponse().getContentAsString();

        // NONE style should NOT have jenkins-alert class
        assertThat(content, containsString("sectioned-view-text\""));
        // INFO style SHOULD have jenkins-alert class
        assertThat(content, containsString("jenkins-alert jenkins-alert-info"));
    }

    @Test
    @Issue("JENKINS-58418")
    void jobWithDotInNameCollision() throws Exception {
        j.createFreeStyleProject("foo.bar");
        j.createFreeStyleProject("foo_bar");
        SectionedView sw = new SectionedView("sw");
        j.jenkins.addView(sw);
        sw.setSections(Arrays.asList(
                new JobGraphsSection("JobGraph", SectionedViewSection.Width.FULL, SectionedViewSection.Positioning.CENTER),
                new ListViewSection("List", SectionedViewSection.Width.FULL, SectionedViewSection.Positioning.CENTER)
        ));

        JenkinsRule.WebClient wc = j.createWebClient();
        wc.getOptions().setThrowExceptionOnFailingStatusCode(false);

        HtmlPage configPage = wc.getPage(sw, "configure");
        HtmlForm form = configPage.getFormByName("viewConfig");
        HtmlButton saveButton = j.getButtonByCaption(form,"Save");
        HtmlPage responsePage = saveButton.click();

        assertThat(responsePage.getWebResponse().getStatusCode(), is(200));
    }

    @Test
    @Issue("JENKINS-18570")
    void jobWithDiscoverButNoReadIsOmitted() throws Exception {
        FreeStyleProject hidden = j.createFreeStyleProject("hidden");
        FreeStyleProject visible = j.createFreeStyleProject("visible");
        SectionedView sw = new SectionedView("sw");
        j.jenkins.addView(sw);
        ListViewSection lvs = new ListViewSection("lvs", SectionedViewSection.Width.FULL, SectionedViewSection.Positioning.CENTER);
        lvs.setJobNames(Set.of("hidden", "visible"));
        sw.setSections(List.of(lvs));

        j.jenkins.setSecurityRealm(j.createDummySecurityRealm());
        j.jenkins.setAuthorizationStrategy(new MockAuthorizationStrategy()
                .grant(Jenkins.READ, View.READ).everywhere().to("alice")
                .grant(Item.READ).onItems(visible).to("alice")
                .grant(Item.DISCOVER).onItems(hidden).to("alice"));

        JenkinsRule.WebClient wc = j.createWebClient().login("alice");
        wc.getOptions().setThrowExceptionOnFailingStatusCode(false);
        Page page = wc.goTo("view/sw/", null);

        assertThat(page.getWebResponse().getStatusCode(), is(200));
        String content = page.getWebResponse().getContentAsString();
        assertThat(content, containsString("job/visible/"));
        assertThat(content, not(containsString("job/hidden/")));
    }

    @Test
    @Issue("JENKINS-21755")
    void sectionAnchorsAreReadableAndUnique() {
        assertThat(SectionedView.anchorsFor(Arrays.asList("Tests", "My Jobs!", "", "<b>Tests</b>", "Zażółć")),
                contains("section-tests", "section-my-jobs", "section-3", "section-tests-2", "section-zażółć"));
    }

    @Test
    @Issue("JENKINS-21755")
    void sectionHeadingsLinkToTheirAnchors() throws Exception {
        j.jenkins.setMarkupFormatter(new RawHtmlMarkupFormatter(false));
        SectionedView sw = new SectionedView("sw");
        j.jenkins.addView(sw);
        sw.setSections(Arrays.asList(
                new ListViewSection("Nightly Builds", SectionedViewSection.Width.FULL, SectionedViewSection.Positioning.CENTER),
                new JobGraphsSection("Graphs", SectionedViewSection.Width.FULL, SectionedViewSection.Positioning.CENTER),
                new TestResultViewSection("Results", SectionedViewSection.Width.FULL, SectionedViewSection.Positioning.CENTER),
                new ViewListingSection("Views", SectionedViewSection.Width.FULL, SectionedViewSection.Positioning.CENTER, List.of(), 1),
                new TextSection("Notes", SectionedViewSection.Width.FULL, SectionedViewSection.Positioning.CENTER, "text", TextSection.Style.INFO),
                new ListViewSection("<a href=\"https://example.com/\">Docs</a>", SectionedViewSection.Width.FULL, SectionedViewSection.Positioning.CENTER)));

        HtmlPage page = j.createWebClient().getPage(sw);

        for (String anchor : List.of("section-nightly-builds", "section-graphs", "section-results", "section-views", "section-notes", "section-docs")) {
            DomElement section = page.getElementById(anchor);
            assertThat(anchor, section, notNullValue());
            DomElement link = (DomElement) section.querySelector("h2 > a.sectioned-view-section-link, h3 > a.sectioned-view-section-link");
            assertThat(anchor, link.getAttribute("href"), is("#" + anchor));
        }
        // a link in the section name stays intact next to the anchor link
        DomElement docs = (DomElement) page.getElementById("section-docs").querySelector("h2 > a[href='https://example.com/']");
        assertThat(docs.getTextContent(), is("Docs"));
    }

    @Test
    void statusCountsCanBeTurnedOffPerSection() throws Exception {
        FreeStyleProject passing = j.createFreeStyleProject("passing");
        j.buildAndAssertSuccess(passing);
        j.createFreeStyleProject("new");
        SectionedView sw = new SectionedView("sw");
        j.jenkins.addView(sw);
        ListViewSection on = new ListViewSection("On", SectionedViewSection.Width.FULL, SectionedViewSection.Positioning.CENTER);
        on.setJobNames(Set.of("passing", "new"));
        ListViewSection off = new ListViewSection("Off", SectionedViewSection.Width.FULL, SectionedViewSection.Positioning.CENTER);
        off.setJobNames(Set.of("passing", "new"));
        off.setShowStatusCounts(false);
        sw.setSections(List.of(on, off));

        j.configRoundtrip(sw);

        HtmlPage page = j.createWebClient().getPage(sw);
        assertThat(page.getElementById("section-on").querySelectorAll(".sectioned-view-summary__item").stream().map(DomNode::asNormalizedText).toList(),
                contains("1 passed", "1 not built"));
        assertThat(page.getElementById("section-off").querySelector(".sectioned-view-summary"), nullValue());
    }

    @Test
    void stackingCanBeTurnedOffPerView() throws Exception {
        SectionedView sw = new SectionedView("sw");
        j.jenkins.addView(sw);
        sw.setSections(List.of(new ListViewSection("List", SectionedViewSection.Width.HALF, SectionedViewSection.Positioning.LEFT)));

        j.configRoundtrip(sw);
        assertThat(sw.isStackWhenNarrow(), is(true));
        assertThat(j.createWebClient().getPage(sw).querySelectorAll(".sectioned-view-sections--stack"), hasSize(1));

        HtmlForm form = j.createWebClient().getPage(sw, "configure").getFormByName("viewConfig");
        form.getInputByName("_.stackWhenNarrow").setChecked(false);
        j.submit(form);
        assertThat(sw.isStackWhenNarrow(), is(false));
        assertThat(j.createWebClient().getPage(sw).querySelectorAll(".sectioned-view-sections--stack"), hasSize(0));

        j.configRoundtrip(sw);
        assertThat(sw.isStackWhenNarrow(), is(false));
    }

    @Test
    void viewsSavedByOlderVersionsShowCountsAndStack() {
        SectionedView sw = new SectionedView("sw");
        sw.setSections(List.of(new ListViewSection("List", SectionedViewSection.Width.HALF, SectionedViewSection.Positioning.LEFT)));
        String xml = Jenkins.XSTREAM2.toXML(sw).replaceAll("<(hideStatusCounts|keepSideBySide)>.*?</\\1>", "");
        assertThat(xml, not(containsString("hideStatusCounts")));
        assertThat(xml, not(containsString("keepSideBySide")));

        SectionedView loaded = (SectionedView) Jenkins.XSTREAM2.fromXML(xml);

        assertThat(loaded.isStackWhenNarrow(), is(true));
        assertThat(loaded.getSections().iterator().next().isShowStatusCounts(), is(true));
    }

    @Test
    void enterInTheJobSearchDoesNotSaveTheView() throws Exception {
        j.createFreeStyleProject("job");
        SectionedView sw = new SectionedView("sw");
        j.jenkins.addView(sw);
        sw.setSections(List.of(new ListViewSection("List", SectionedViewSection.Width.FULL, SectionedViewSection.Positioning.CENTER)));

        HtmlPage page = j.createWebClient().getPage(sw, "configure");
        HtmlInput search = (HtmlInput) page.querySelector(".sectioned-view-picker input[type=search]");
        search.type('\n');

        HtmlPage after = (HtmlPage) page.getWebClient().getCurrentWindow().getEnclosedPage();
        assertThat(after.getUrl().getPath(), endsWith("/configure"));
    }
}
