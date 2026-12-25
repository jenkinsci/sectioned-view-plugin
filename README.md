# Jenkins Sectioned View Plugin

[![Jenkins Plugin](https://img.shields.io/jenkins/plugin/v/sectioned-view.svg)](https://plugins.jenkins.io/sectioned-view)
[![Changelog](https://img.shields.io/github/v/tag/jenkinsci/sectioned-view-plugin?label=changelog)](https://github.com/jenkinsci/sectioned-view-plugin/releases)
[![Jenkins Plugin Installs](https://img.shields.io/jenkins/plugin/i/sectioned-view.svg?color=blue)](https://plugins.jenkins.io/sectioned-view)
[![Contributors](https://img.shields.io/github/contributors/jenkinsci/sectioned-view-plugin.svg)](https://github.com/jenkinsci/sectioned-view-plugin/graphs/contributors)

Provides a new view implementation that can be divided into sections. Each section can display different information about the selected jobs. An extension point is also provided to define new types of sections.

![Example of a sectioned view](images/sectioned-view_layout.png)

## Section types

You can combine any number of these sections in a view:

- **List View Section**: a list of jobs with configurable columns.
- **Test Result Section**: test result trend graphs for the selected jobs.
- **Job Graphs Section**: an overview of the supported trend graphs for the selected jobs.
- **Text Section**: a block of text, which can be styled as a note, info, warning or tip.
- **View Listing Section**: links to your other views. It supports the [Nested View plugin](https://plugins.jenkins.io/nested-view/) for hierarchical views.
- **Folder Listing Section**: links to folders and their contents. It requires the [Folders plugin](https://plugins.jenkins.io/cloudbees-folder/).

## Configuration

After installing the plugin, "Sectioned View" is available as an option when creating a new view.

![Selecting Sectioned View when creating a view](images/addview.png)

Edit the view to add and organise its sections. Each section can have an optional name, which is shown as its header.

![Adding sections to a view](images/configuration.png)

Expand the "Advanced" area of a section to configure it further, including its width (Full, 1/2, 1/3 or 2/3) and alignment (Center, Left or Right).

### View Listing Section

Select the views you want to list. Each selected view is given its own box. If you use nested views, the views inside a selected view are listed in its box.

![Configuring a View Listing Section](images/sectioned-view_view-listing-config.png)

### Folder Listing Section

Select the folders you want to list. In the "Advanced" area you can also set how many levels of subfolders to show, hide jobs, and filter the contents by name with a regular expression.

## Extensions

New section types can be implemented by extending `SectionedViewSection` as shown below:

```java
public class MyCustomViewSection extends SectionedViewSection {

    @DataBoundConstructor
    public MyCustomViewSection(String name, Width width, Positioning alignment) {
        super(name, width, alignment);
    }

    @Extension
    public static final class DescriptorImpl extends SectionedViewSectionDescriptor {

        @Override
        public String getDisplayName() {
            return "My Custom Section";
        }
    }
}
```

Then create a matching `main.jelly` to display the jobs in this section:

```xml
<?jelly escape-by-default='true'?>
<j:jelly xmlns:j="jelly:core">
  <j:set var="sectionItems" value="${section.getItems(it.ownerItemGroup)}"/>
  <j:if test="${section.name.length() > 0}">
    <h2>${section.name}</h2>
  </j:if>
  <j:if test="${empty(sectionItems)}">
    <p>No jobs in this section.</p>
  </j:if>
  <j:forEach var="job" items="${sectionItems}">
    <p>${job.fullDisplayName}</p>
  </j:forEach>
</j:jelly>
```